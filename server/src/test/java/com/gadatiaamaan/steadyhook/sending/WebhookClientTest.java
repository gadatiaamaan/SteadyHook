package com.gadatiaamaan.steadyhook.sending;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gadatiaamaan.steadyhook.FakeReceiver;
import com.gadatiaamaan.steadyhook.TestSettings;
import com.gadatiaamaan.steadyhook.config.SteadyHookProperties;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class WebhookClientTest {

    private static final String SECRET = WebhookSigner.newSecret();

    private final FakeReceiver receiver = new FakeReceiver();
    private WebhookClient client = clientWithPrivateNetworks(true);

    @AfterEach
    void close() throws IOException {
        client.close();
        receiver.close();
    }

    @Test
    void sendsASignedRequest() {
        SendResult result = send();

        assertThat(result.succeeded()).isTrue();
        assertThat(result.responseBody()).isEqualTo("status 200");
        FakeReceiver.Received request = receiver.received().getFirst();
        assertThat(request.id()).isEqualTo("msg_7");
        assertThat(request.body())
                .isEqualTo("{\"type\":\"order.created\",\"timestamp\":\"2026-01-02T03:04:05Z\",\"data\":{\"total\":12}}");
        assertThat(request.signature()).isEqualTo(
                WebhookSigner.sign(SECRET, "msg_7", Long.parseLong(request.timestamp()), request.body()));
    }

    @Test
    void neverConnectsToAPrivateAddress() throws IOException {
        client.close();
        client = clientWithPrivateNetworks(false);

        SendResult result = send();

        assertThat(result.statusCode()).isNull();
        assertThat(result.error()).contains("not allowed");
        assertThat(receiver.received()).isEmpty();
    }

    @Test
    void doesNotFollowRedirects() {
        receiver.replyWith(exchange -> {
            exchange.getResponseHeaders().set("Location", "/elsewhere");
            exchange.sendResponseHeaders(302, -1);
        });

        assertThat(send().statusCode()).isEqualTo(302);
        assertThat(receiver.received()).hasSize(1);
    }

    /** Each byte arrives well within the limit, but the whole reply would take far too long. */
    @Test
    void givesUpOnAReplyThatTricklesIn() {
        receiver.replyWith(exchange -> {
            exchange.sendResponseHeaders(200, 100);
            for (int i = 0; i < 100; i++) {
                exchange.getResponseBody().write('x');
                exchange.getResponseBody().flush();
                sleep(100);
            }
        });

        SendResult result = send();

        assertThat(result.succeeded()).isFalse();
        assertThat(result.error()).contains("No complete response");
        assertThat(result.durationMs()).isBetween(900, 3_000);
    }

    @Test
    void savesOnlyTheStartOfALongReply() {
        receiver.replyWith(exchange -> {
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().write("y".repeat(100_000).getBytes());
        });

        assertThat(send().responseBody()).hasSize(1024);
    }

    @Test
    void reportsAReceiverThatIsNotThere() {
        receiver.close();

        SendResult result = send();

        assertThat(result.statusCode()).isNull();
        assertThat(result.error()).isNotBlank();
        assertThat(result.receiverIsStruggling()).isTrue();
    }

    @Test
    void doesNotReuseAConnectionThatTheReceiverClosed() throws IOException {
        try (ServerSocket server = new ServerSocket(0)) {
            Thread.startVirtualThread(() -> replyAndHangUp(server));
            String url = "http://127.0.0.1:" + server.getLocalPort();

            for (int i = 0; i < 3; i++) {
                assertThat(send(url).succeeded()).isTrue();
                sleep(100);
            }
        }
    }

    /** Replies as if the connection will stay open, and then closes it. */
    private static void replyAndHangUp(ServerSocket server) {
        while (!server.isClosed()) {
            try (Socket connection = server.accept()) {
                connection.getInputStream().read(new byte[8192]);
                connection.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n".getBytes());
                connection.getOutputStream().flush();
                sleep(50);
            } catch (IOException e) {
                return;
            }
        }
    }

    private SendResult send() {
        return send(receiver.url());
    }

    private SendResult send(String url) {
        return client.send(new ClaimedDelivery(7, 1, 0, Instant.now(), 1, url, SECRET,
                "order.created", "{\"total\":12}", Instant.parse("2026-01-02T03:04:05Z")));
    }

    private static WebhookClient clientWithPrivateNetworks(boolean allowed) {
        SteadyHookProperties properties = TestSettings.withPrivateNetworks(allowed);
        return new WebhookClient(properties, new AddressGuard(properties), new ObjectMapper());
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
