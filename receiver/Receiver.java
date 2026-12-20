import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * A practice receiver that stands in for other companies' apps. It can be broken on purpose, and it counts
 * what arrives so tests can prove that nothing went missing.
 *
 * <p>It is also an example of how to receive webhooks: check the signature first, then ignore repeats.
 * Run it with "java Receiver.java". It needs nothing besides Java 21.
 */
public class Receiver {

    private static final int PORT = 9000;
    private static final long NORMAL_REPLY_MS = 20;
    private static final long SLOW_REPLY_MS = 30_000;
    private static final long MAX_AGE_SECONDS = 300;
    private static final Pattern CHANGE = Pattern.compile("\"app\"\\s*:\\s*\"(\\w+)\".*\"mode\"\\s*:\\s*\"(\\w+)\"");

    private enum Mode { WORKING, DOWN, SLOW }

    /** One pretend app, such as one that texts reminders. */
    private static class App {
        volatile Mode mode = Mode.WORKING;
        final AtomicLong accepted = new AtomicLong();
        final Set<String> messageIds = ConcurrentHashMap.newKeySet();
    }

    private final Map<String, App> apps = Map.of("reminders", new App(), "schedule", new App());
    private final byte[] key;

    private Receiver(String secret) {
        this.key = Base64.getDecoder().decode(secret.substring("whsec_".length()));
    }

    public static void main(String[] args) throws IOException {
        Receiver receiver = new Receiver(System.getenv("WEBHOOK_SECRET"));
        HttpServer server = HttpServer.create(new InetSocketAddress(PORT), 1024);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/control", receiver::handleControl);
        receiver.apps.forEach((name, app) ->
                server.createContext("/" + name, exchange -> receiver.handleWebhook(exchange, app)));
        server.start();
        System.out.println("Receiver is listening on port " + PORT);
    }

    private void handleWebhook(HttpExchange exchange, App app) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        pause(app.mode == Mode.SLOW ? SLOW_REPLY_MS : NORMAL_REPLY_MS);
        if (app.mode == Mode.DOWN) {
            reply(exchange, 503, "{\"error\":\"This app is down\"}");
        } else if (!isSignedCorrectly(exchange, body)) {
            reply(exchange, 401, "{\"error\":\"The signature is wrong\"}");
        } else if (body.contains("\"broken\":true")) {
            reply(exchange, 400, "{\"error\":\"This event makes no sense\"}");
        } else {
            app.accepted.incrementAndGet();
            boolean isNew = app.messageIds.add(exchange.getRequestHeaders().getFirst("webhook-id"));
            reply(exchange, 200, "{\"repeat\":" + !isNew + "}");
        }
    }

    private boolean isSignedCorrectly(HttpExchange exchange, String body) {
        String id = exchange.getRequestHeaders().getFirst("webhook-id");
        String timestamp = exchange.getRequestHeaders().getFirst("webhook-timestamp");
        String signature = exchange.getRequestHeaders().getFirst("webhook-signature");
        if (id == null || timestamp == null || signature == null || !isRecent(timestamp)) {
            return false;
        }
        String expected = "v1," + sign(id + "." + timestamp + "." + body);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean isRecent(String timestamp) {
        try {
            long age = System.currentTimeMillis() / 1000 - Long.parseLong(timestamp);
            return Math.abs(age) <= MAX_AGE_SECONDS;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private String sign(String content) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** GET shows each app's mode and counts. PUT changes a mode, as in {"app":"schedule","mode":"DOWN"}. */
    private void handleControl(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        if (exchange.getRequestMethod().equals("PUT") && !changeMode(body)) {
            reply(exchange, 400, "{\"error\":\"Expected an app and a mode\"}");
            return;
        }
        reply(exchange, 200, "{\"reminders\":" + describe("reminders") + ",\"schedule\":" + describe("schedule") + "}");
    }

    private boolean changeMode(String body) {
        Matcher change = CHANGE.matcher(body);
        if (!change.find() || !apps.containsKey(change.group(1))) {
            return false;
        }
        try {
            apps.get(change.group(1)).mode = Mode.valueOf(change.group(2));
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private String describe(String name) {
        App app = apps.get(name);
        long unique = app.messageIds.size();
        return "{\"mode\":\"%s\",\"received\":%d,\"repeats\":%d}"
                .formatted(app.mode, unique, Math.max(0, app.accepted.get() - unique));
    }

    private static void reply(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
