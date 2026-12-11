# Session 18 - Bài tập 3: [Custom Appender] Bắn cảnh báo ERROR lên Slack/Discord

Mỗi khi hệ thống ghi log mức `ERROR` (ví dụ `log.error("Lỗi DB")`), một tin nhắn **màu đỏ** được gửi ngay vào kênh Discord (hoặc Slack) của đội Dev.

## 1. Code custom appender
`src/main/java/com/storex/common/logging/DiscordAppender.java`
```java
public class DiscordAppender extends AppenderBase<ILoggingEvent> {

    @Override
    public void start() {
        if (webhookUrl == null || webhookUrl.isBlank()) {
            addWarn("chua cau hinh webhookUrl => tat canh bao");
            return;                                  // không start => append() không bao giờ chạy
        }
        httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(timeoutSeconds)).build();
        super.start();
    }

    @Override
    protected void append(ILoggingEvent event) {
        if (event.getLevel().levelInt != Level.ERROR_INT) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(
                    "slack".equalsIgnoreCase(platform) ? buildSlackPayload(event) : buildDiscordPayload(event));

            HttpRequest request = HttpRequest.newBuilder(URI.create(webhookUrl))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())   // gửi bất đồng bộ
                    .thenAccept(res -> { if (res.statusCode() >= 300) addError("Webhook tra ve HTTP " + res.statusCode()); })
                    .exceptionally(ex -> { addError("Khong gui duoc canh bao", ex); return null; });
        } catch (Exception e) {
            addError("Loi khi tao payload canh bao", e);
        }
    }
    ...
}
```
Điểm chính:
- Dùng `java.net.http.HttpClient` (có sẵn trong JDK 11+), không dùng `RestTemplate` vì appender được Logback khởi tạo **trước** khi Spring tạo bean.
- Payload Discord dùng **embed** `color = 0xE74C3C` (đỏ), gồm: message, service, thread, logger, `requestId` (lấy từ MDC của bài 2) và stack trace (cắt bớt cho vừa giới hạn 4096 ký tự của Discord).
- Có hỗ trợ Slack: đặt `platform=slack` để gửi attachment màu đỏ theo định dạng Slack Incoming Webhook.
- **Không** dùng SLF4J logger bên trong appender (sẽ đệ quy vô hạn). Lỗi nội bộ báo qua `addError()` của Logback.
- Không cấu hình webhook thì appender tự tắt, ứng dụng vẫn chạy bình thường.

## 2. Cấu hình `logback-spring.xml`
```xml
<springProperty name="WEBHOOK_URL" source="alert.discord.webhook-url" defaultValue=""/>
<springProperty name="ALERT_PLATFORM" source="alert.discord.platform" defaultValue="discord"/>

<appender name="DISCORD" class="com.storex.common.logging.DiscordAppender">
    <webhookUrl>${WEBHOOK_URL}</webhookUrl>
    <platform>${ALERT_PLATFORM}</platform>
    <appName>${APP_NAME}</appName>
    <username>StoreX Alert</username>
</appender>

<!-- Bọc AsyncAppender: Discord chậm/sập cũng không làm chậm request -->
<appender name="ASYNC_DISCORD" class="ch.qos.logback.classic.AsyncAppender">
    <filter class="ch.qos.logback.classic.filter.ThresholdFilter">
        <level>ERROR</level>
    </filter>
    <queueSize>500</queueSize>
    <discardingThreshold>0</discardingThreshold>
    <neverBlock>true</neverBlock>
    <appender-ref ref="DISCORD"/>
</appender>

<root level="INFO">
    <appender-ref ref="CONSOLE"/>
    <appender-ref ref="ASYNC_DISCORD"/>
</root>
```

`application.yml`: webhook URL **không** ghi cứng trong code mà lấy từ biến môi trường (webhook URL là bí mật, ai có nó đều gửi được tin vào kênh):
```yaml
alert:
  discord:
    webhook-url: ${DISCORD_WEBHOOK_URL:}
    platform: ${ALERT_PLATFORM:discord}
```

## 3. Chạy với Discord thật
1. Discord → kênh của đội Dev → **Edit Channel → Integrations → Webhooks → New Webhook** → **Copy Webhook URL**.
2. Chạy ứng dụng:
   ```powershell
   $env:DISCORD_WEBHOOK_URL = "https://discord.com/api/webhooks/xxxx/yyyy"
   mvn spring-boot:run
   ```
3. Gọi API test:

| API | Log | Gửi Discord? |
|---|---|---|
| `GET /api/test/db-error` | `log.error("Lỗi DB")` | Có |
| `GET /api/test/db-exception` | `log.error("Lỗi DB khi luu don hang", e)` kèm `SQLException` | Có, kèm stack trace |
| `GET /api/payments/pay?userId=u02&orderId=ORD-002&amount=5000000` | `Transaction Failed` | Có |
| `GET /api/test/warn` | `log.warn(...)` | Không |

Với Slack: đặt thêm `$env:ALERT_PLATFORM = "slack"` và dùng Slack Incoming Webhook URL.

## 4. Kiểm thử trên máy (không cần Discord)
`scripts/MockWebhookServer.java` là một webhook giả lập Discord (trả về `204`), in và lưu mọi payload nhận được:
```bash
java scripts/MockWebhookServer.java 9999
# terminal khác
DISCORD_WEBHOOK_URL=http://localhost:9999/api/webhooks/test java -jar target/storex-backend-0.0.1-SNAPSHOT.jar
curl http://localhost:8080/api/test/warn
curl http://localhost:8080/api/test/db-error
curl http://localhost:8080/api/test/db-exception
curl "http://localhost:8080/api/payments/pay?userId=u02&orderId=ORD-002&amount=5000000"
```

### Kết quả
- Webhook nhận đúng **3** tin nhắn cho 3 log ERROR; log WARN **không** bị gửi.
- Payload thực tế nhận được khi chạy `log.error("Lỗi DB")`:
```json
{"username":"StoreX Alert","embeds":[{"title":":rotating_light: ERROR - Lỗi DB","color":15158332,"fields":[{"name":"Service","value":"storex-backend","inline":true},{"name":"Level","value":"ERROR","inline":true},{"name":"Thread","value":"http-nio-8080-exec-3","inline":true},{"name":"Logger","value":"com.storex.alert.AlertTestController","inline":false},{"name":"Request ID","value":"8582fc03-1c07-4238-94a9-420db47787e5","inline":false}],"timestamp":"2026-12-11T04:27:48.331Z"}]}
```
  (`color: 15158332` = `#E74C3C`: Discord hiển thị thanh màu đỏ bên trái tin nhắn.)
- Khi webhook bị sập: API `/api/test/db-error` vẫn trả về `HTTP 200` trong **0.0098s**, ứng dụng không bị ảnh hưởng.
- Khi không đặt `DISCORD_WEBHOOK_URL`: appender tự tắt, ứng dụng chạy bình thường.

## 5. Hướng mở rộng
- Chống spam: gom các lỗi giống nhau trong 1 phút thành 1 tin nhắn (Discord giới hạn khoảng 30 request/phút cho mỗi webhook).
- Chỉ bật cảnh báo ở profile `prod` bằng `<springProfile name="prod">`.
