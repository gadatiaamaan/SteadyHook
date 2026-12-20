package com.gadatiaamaan.steadyhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.kafka.KafkaContainer;

/** Runs the whole application with real PostgreSQL and Kafka. Delays are short so the tests are quick. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "steadyhook.allow-private-networks=true",
        "steadyhook.sending.max-in-progress-per-endpoint=10",
        "steadyhook.sending.request-timeout=1s",
        "steadyhook.sending.lease=3s",
        "steadyhook.check-leases-every=200ms",
        "steadyhook.retry.max-attempts=3",
        "steadyhook.retry.first-delay=100ms",
        "steadyhook.retry.max-delay=200ms",
        "steadyhook.pause.after-failures=5",
        "steadyhook.pause.duration=500ms"})
abstract class IntegrationTest {

    /** Shared by every test class, and removed by Testcontainers when the tests end. */
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

    static {
        POSTGRES.start();
        KAFKA.start();
    }

    @Autowired
    TestRestTemplate http;

    @Autowired
    JdbcClient db;

    FakeReceiver receiver;

    @BeforeEach
    void startFresh() {
        db.sql("delete from events").update();
        db.sql("delete from endpoints").update();
        receiver = new FakeReceiver();
    }

    @AfterEach
    void stopReceiver() {
        receiver.close();
    }

    long addEndpoint(FakeReceiver target, String... eventTypes) {
        JsonNode created = post("/api/endpoints",
                Map.of("name", "Test", "url", target.url(), "eventTypes", List.of(eventTypes)), HttpStatus.CREATED);
        return created.at("/endpoint/id").asLong();
    }

    long sendEvent(String type) {
        return post("/api/events", Map.of("type", type, "data", Map.of("total", 12)), HttpStatus.ACCEPTED)
                .get("id").asLong();
    }

    void sendEvents(String type, int count) {
        var events = IntStream.range(0, count)
                .mapToObj(number -> Map.of("type", type, "data", Map.of("number", number)))
                .toList();
        post("/api/events/batch", Map.of("events", events), HttpStatus.ACCEPTED);
    }

    JsonNode post(String path, Object body, HttpStatus expected) {
        return exchange(HttpMethod.POST, path, body, expected);
    }

    JsonNode get(String path) {
        return exchange(HttpMethod.GET, path, null, HttpStatus.OK);
    }

    JsonNode exchange(HttpMethod method, String path, Object body, HttpStatus expected) {
        ResponseEntity<JsonNode> response = http.exchange(path, method, new HttpEntity<>(body), JsonNode.class);
        assertThat(response.getStatusCode()).as("%s %s returned %s", method, path, response.getBody())
                .isEqualTo(expected);
        return response.getBody();
    }

    int count(String status) {
        return db.sql("select count(*) from deliveries where status = ?").param(status).query(Integer.class).single();
    }

    void waitUntil(Runnable assertion) {
        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(50))
                .untilAsserted(assertion::run);
    }
}
