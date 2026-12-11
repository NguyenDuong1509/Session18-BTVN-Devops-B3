import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;

/**
 * Webhook gia lap Discord de test tren may local (khong can tai khoan Discord).
 * Chay: java scripts/MockWebhookServer.java 9999
 * Roi dat DISCORD_WEBHOOK_URL=http://localhost:9999/api/webhooks/test
 * Moi payload nhan duoc se in ra console va ghi them vao file received-webhooks.jsonl
 */
public class MockWebhookServer {
    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 9999;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", exchange -> {
            try (InputStream in = exchange.getRequestBody()) {
                String body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                System.out.println("[" + LocalTime.now() + "] " + exchange.getRequestMethod() + " "
                        + exchange.getRequestURI() + " Content-Type=" + exchange.getRequestHeaders().getFirst("Content-Type"));
                System.out.println(body);
                Files.writeString(Path.of("received-webhooks.jsonl"), body + System.lineSeparator(),
                        StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            }
            // Discord tra ve 204 No Content khi nhan webhook thanh cong
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
        System.out.println("Mock webhook dang lang nghe tai http://localhost:" + port);
    }
}
