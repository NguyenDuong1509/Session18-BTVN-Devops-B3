package com.storex.common.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.AppenderBase;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Logback appender: moi log muc ERROR se duoc ban len Webhook cua Discord (hoac Slack).
 *
 * <p>Cau hinh trong logback-spring.xml:
 * <pre>
 * &lt;appender name="DISCORD" class="com.storex.common.logging.DiscordAppender"&gt;
 *     &lt;webhookUrl&gt;https://discord.com/api/webhooks/...&lt;/webhookUrl&gt;
 *     &lt;platform&gt;discord&lt;/platform&gt;   &lt;!-- hoac slack --&gt;
 * &lt;/appender&gt;
 * </pre>
 *
 * <p>Luu y: KHONG duoc dung SLF4J logger ben trong appender (de quy vo han).
 * Loi noi bo duoc bao qua addError()/addWarn() cua Logback status.
 */
public class DiscordAppender extends AppenderBase<ILoggingEvent> {

    /** Mau do cua thanh ben trai embed Discord (#E74C3C). */
    private static final int RED = 0xE74C3C;
    /** Gioi han do dai description cua embed Discord la 4096 ky tu. */
    private static final int MAX_STACK_TRACE = 3500;
    private static final int MAX_MESSAGE = 1000;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpClient httpClient;

    // ===== Cac thuoc tinh cau hinh duoc tu XML (Logback goi setter) =====
    private String webhookUrl;
    private String platform = "discord";
    private String appName = "storex-backend";
    private String username = "StoreX Alert";
    private int timeoutSeconds = 5;

    @Override
    public void start() {
        if (webhookUrl == null || webhookUrl.isBlank()) {
            addWarn("DiscordAppender [" + getName() + "]: chua cau hinh webhookUrl => tat canh bao Discord/Slack");
            return; // khong start => append() khong bao gio duoc goi
        }
        httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(timeoutSeconds))
                .build();
        super.start();
    }

    @Override
    protected void append(ILoggingEvent event) {
        // Chi xu ly log muc ERROR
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

            // Gui bat dong bo: khong bat thread nghiep vu cho Discord/Slack phan hoi
            httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenAccept(response -> {
                        if (response.statusCode() >= 300) {
                            addError("Webhook tra ve HTTP " + response.statusCode() + ": " + response.body());
                        }
                    })
                    .exceptionally(ex -> {
                        addError("Khong gui duoc canh bao toi webhook", ex);
                        return null;
                    });
        } catch (Exception e) {
            addError("Loi khi tao payload canh bao", e);
        }
    }

    /** Payload Discord: dung embed mau do de hien thi "thong bao do". */
    private Map<String, Object> buildDiscordPayload(ILoggingEvent event) {
        List<Map<String, Object>> fields = new ArrayList<>();
        fields.add(field("Service", appName, true));
        fields.add(field("Level", event.getLevel().toString(), true));
        fields.add(field("Thread", event.getThreadName(), true));
        fields.add(field("Logger", event.getLoggerName(), false));
        String requestId = event.getMDCPropertyMap().get("requestId");
        if (requestId != null) {
            fields.add(field("Request ID", requestId, false));
        }

        Map<String, Object> embed = new LinkedHashMap<>();
        embed.put("title", ":rotating_light: ERROR - " + truncate(event.getFormattedMessage(), 200));
        embed.put("color", RED);
        embed.put("fields", fields);
        String stackTrace = stackTrace(event);
        if (stackTrace != null) {
            embed.put("description", "```\n" + stackTrace + "\n```");
        }
        embed.put("timestamp", Instant.ofEpochMilli(event.getTimeStamp()).toString());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("username", username);
        payload.put("embeds", List.of(embed));
        return payload;
    }

    /** Payload Slack Incoming Webhook: dung attachment mau do. */
    private Map<String, Object> buildSlackPayload(ILoggingEvent event) {
        StringBuilder text = new StringBuilder()
                .append("*Service:* ").append(appName)
                .append("\n*Logger:* ").append(event.getLoggerName())
                .append("\n*Thread:* ").append(event.getThreadName());
        String requestId = event.getMDCPropertyMap().get("requestId");
        if (requestId != null) {
            text.append("\n*Request ID:* ").append(requestId);
        }
        String stackTrace = stackTrace(event);
        if (stackTrace != null) {
            text.append("\n```").append(stackTrace).append("```");
        }

        Map<String, Object> attachment = new LinkedHashMap<>();
        attachment.put("color", "#E74C3C");
        attachment.put("title", ":rotating_light: ERROR - " + truncate(event.getFormattedMessage(), 200));
        attachment.put("text", text.toString());
        attachment.put("ts", event.getTimeStamp() / 1000);

        return Map.of("attachments", List.of(attachment));
    }

    private static Map<String, Object> field(String name, String value, boolean inline) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("name", name);
        f.put("value", truncate(value, MAX_MESSAGE));
        f.put("inline", inline);
        return f;
    }

    private static String stackTrace(ILoggingEvent event) {
        IThrowableProxy throwable = event.getThrowableProxy();
        return throwable == null ? null : truncate(ThrowableProxyUtil.asString(throwable), MAX_STACK_TRACE);
    }

    private static String truncate(String s, int max) {
        if (s == null || s.isEmpty()) {
            return "-";
        }
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    // ===== Setter cho Logback =====
    public void setWebhookUrl(String webhookUrl) { this.webhookUrl = webhookUrl; }
    public void setPlatform(String platform) { this.platform = platform; }
    public void setAppName(String appName) { this.appName = appName; }
    public void setUsername(String username) { this.username = username; }
    public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
}
