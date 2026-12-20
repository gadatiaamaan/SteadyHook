package com.gadatiaamaan.steadyhook.sending;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gadatiaamaan.steadyhook.config.SteadyHookProperties;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.springframework.stereotype.Component;

/** Sends one signed webhook and reports what happened. It never throws for a problem on the receiver's side. */
@Component
public class WebhookClient {

    private static final int SAVED_RESPONSE_BYTES = 1024;

    private final CloseableHttpClient http;
    private final ObjectMapper json;
    private final Duration requestTimeout;
    private final ScheduledExecutorService deadlines = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("webhook-deadlines").daemon().factory());

    public WebhookClient(SteadyHookProperties properties, AddressGuard addressGuard, ObjectMapper json) {
        this.json = json;
        this.requestTimeout = properties.sending().requestTimeout();
        this.http = createHttpClient(properties.sending(), addressGuard);
    }

    private static CloseableHttpClient createHttpClient(SteadyHookProperties.Sending settings,
            AddressGuard addressGuard) {
        Timeout timeout = Timeout.of(settings.requestTimeout());
        var connections = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(addressGuard)
                .setMaxConnTotal(settings.maxInProgressPerServer())
                .setMaxConnPerRoute(settings.maxInProgressPerServer())
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(timeout)
                        .setSocketTimeout(timeout)
                        // Receivers close idle connections whenever they like, so check before using one again.
                        .setValidateAfterInactivity(TimeValue.ZERO_MILLISECONDS)
                        .build())
                .build();
        return HttpClients.custom()
                .setConnectionManager(connections)
                .setDefaultRequestConfig(RequestConfig.custom().setResponseTimeout(timeout).build())
                .setUserAgent("SteadyHook/1.0")
                // Retries are SteadyHook's job, and following a redirect could lead somewhere the user didn't choose.
                .disableAutomaticRetries()
                .disableRedirectHandling()
                .disableCookieManagement()
                .disableContentCompression()
                .build();
    }

    public SendResult send(ClaimedDelivery delivery) {
        long startedAt = System.nanoTime();
        AtomicBoolean timedOut = new AtomicBoolean();
        HttpPost request = createRequest(delivery);
        // The client's own timeouts restart with every byte, so a receiver that trickles a reply could hold on forever.
        ScheduledFuture<?> deadline = deadlines.schedule(() -> {
            timedOut.set(true);
            request.abort();
        }, requestTimeout.toMillis(), TimeUnit.MILLISECONDS);

        try (ClassicHttpResponse response = http.executeOpen(null, request, null)) {
            String body = readStart(response.getEntity());
            return new SendResult(response.getCode(), null, body, millisSince(startedAt));
        } catch (IOException | RuntimeException e) {
            String error = timedOut.get() ? "No complete response within " + requestTimeout.toSeconds() + " seconds"
                    : describe(e);
            return new SendResult(null, error, null, millisSince(startedAt));
        } finally {
            deadline.cancel(false);
        }
    }

    private HttpPost createRequest(ClaimedDelivery delivery) {
        String body = createBody(delivery);
        long timestamp = Instant.now().getEpochSecond();
        HttpPost request = new HttpPost(delivery.url());
        request.setEntity(new StringEntity(body, ContentType.APPLICATION_JSON));
        request.setHeader("webhook-id", delivery.messageId());
        request.setHeader("webhook-timestamp", timestamp);
        request.setHeader("webhook-signature",
                WebhookSigner.sign(delivery.secret(), delivery.messageId(), timestamp, body));
        return request;
    }

    /** The payload is already valid JSON, so it goes in exactly as it was received. */
    private String createBody(ClaimedDelivery delivery) {
        try {
            return "{\"type\":%s,\"timestamp\":\"%s\",\"data\":%s}".formatted(
                    json.writeValueAsString(delivery.eventType()), delivery.eventCreatedAt(), delivery.payload());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Any text can be written as JSON", e);
        }
    }

    /** Saves enough of the response to debug with, without letting a huge one fill the database. */
    private static String readStart(HttpEntity entity) throws IOException {
        if (entity == null) {
            return null;
        }
        try (InputStream content = entity.getContent()) {
            String text = new String(content.readNBytes(SAVED_RESPONSE_BYTES), StandardCharsets.UTF_8);
            // PostgreSQL can't store this character in text.
            return text.replace("\u0000", "");
        }
    }

    private static String describe(Exception error) {
        String message = error.getMessage();
        return error.getClass().getSimpleName() + (message == null ? "" : ": " + message);
    }

    private static int millisSince(long startedAt) {
        return (int) TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    @PreDestroy
    void close() throws IOException {
        deadlines.shutdownNow();
        http.close();
    }
}
