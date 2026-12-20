package com.gadatiaamaan.steadyhook;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.gadatiaamaan.steadyhook.FakeReceiver.Received;
import com.gadatiaamaan.steadyhook.sending.WebhookSigner;
import java.util.HashSet;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

/** What users see: events go out, retries happen, and failures can be sent again. */
class DeliveryIT extends IntegrationTest {

    @Test
    void deliversToEveryEndpointThatWantsTheEvent() {
        try (FakeReceiver wantsEverything = new FakeReceiver(); FakeReceiver wantsRefunds = new FakeReceiver()) {
            addEndpoint(receiver, "order.created", "order.shipped");
            addEndpoint(wantsEverything, "*");
            addEndpoint(wantsRefunds, "refund.issued");

            sendEvent("order.created");

            waitUntil(() -> assertThat(count("DELIVERED")).isEqualTo(2));
            assertThat(receiver.received()).hasSize(1);
            assertThat(wantsEverything.received()).hasSize(1);
            assertThat(wantsRefunds.received()).isEmpty();
        }
    }

    @Test
    void signsWithTheSecretShownWhenTheEndpointWasAdded() {
        String secret = post("/api/endpoints",
                Map.of("name", "Shop", "url", receiver.url(), "eventTypes", new String[] {"*"}), HttpStatus.CREATED)
                .get("secret").asText();

        sendEvent("order.created");

        waitUntil(() -> assertThat(receiver.received()).hasSize(1));
        Received request = receiver.received().getFirst();
        assertThat(request.signature()).isEqualTo(
                WebhookSigner.sign(secret, request.id(), Long.parseLong(request.timestamp()), request.body()));
        assertThat(get("/api/endpoints").toString()).doesNotContain(secret);
    }

    @Test
    void triesAgainWithTheSameIdAndBody() {
        addEndpoint(receiver, "*");
        receiver.replyWith(exchange ->
                FakeReceiver.status(receiver.received().size() < 3 ? 503 : 200).to(exchange));

        sendEvent("order.created");

        waitUntil(() -> assertThat(count("DELIVERED")).isEqualTo(1));
        assertThat(receiver.received()).hasSize(3);
        assertThat(receiver.received()).extracting(Received::id).containsOnly(receiver.received().getFirst().id());
        assertThat(receiver.received()).extracting(Received::body).containsOnly(receiver.received().getFirst().body());
    }

    @Test
    void keepsAFailedDeliveryUntilItIsSentAgain() {
        addEndpoint(receiver, "*");
        receiver.replyWith(FakeReceiver.status(400));
        sendEvent("order.created");
        waitUntil(() -> assertThat(count("FAILED")).isEqualTo(1));

        long id = get("/api/deliveries?status=FAILED").get(0).get("id").asLong();
        JsonNode details = get("/api/deliveries/" + id);
        assertThat(details.get("history")).hasSize(3);
        assertThat(details.at("/history/0/statusCode").asInt()).isEqualTo(400);
        assertThat(details.at("/history/0/responseBody").asText()).isEqualTo("status 400");
        assertThat(details.at("/payload/total").asInt()).isEqualTo(12);

        receiver.replyWith(FakeReceiver.status(200));
        post("/api/deliveries/" + id + "/retry", null, HttpStatus.OK);

        waitUntil(() -> assertThat(count("DELIVERED")).isEqualTo(1));
        assertThat(get("/api/deliveries/" + id).get("history")).hasSize(4);
        post("/api/deliveries/" + id + "/retry", null, HttpStatus.CONFLICT);
    }

    @Test
    void sendsEveryFailedDeliveryAgain() {
        addEndpoint(receiver, "*");
        receiver.replyWith(FakeReceiver.status(400));
        sendEvents("order.created", 5);
        waitUntil(() -> assertThat(count("FAILED")).isEqualTo(5));

        receiver.replyWith(FakeReceiver.status(200));
        JsonNode response = post("/api/deliveries/retry-failed", null, HttpStatus.OK);

        assertThat(response.get("retried").asInt()).isEqualTo(5);
        waitUntil(() -> assertThat(count("DELIVERED")).isEqualTo(5));
    }

    @Test
    void sendsAnEventOnceWhenItsKeyIsRepeated() {
        addEndpoint(receiver, "*");
        Map<String, Object> event = Map.of("type", "order.created", "data", Map.of(), "idempotencyKey", "order-1");

        JsonNode first = post("/api/events", event, HttpStatus.ACCEPTED);
        JsonNode second = post("/api/events", event, HttpStatus.ACCEPTED);

        assertThat(first.get("duplicate").asBoolean()).isFalse();
        assertThat(second.get("duplicate").asBoolean()).isTrue();
        assertThat(second.get("id")).isEqualTo(first.get("id"));
        assertThat(db.sql("select count(*) from deliveries").query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void deliversALargeBatchWithNothingMissingOrRepeated() {
        addEndpoint(receiver, "*");

        sendEvents("order.created", 1000);

        waitUntil(() -> assertThat(count("DELIVERED")).isEqualTo(1000));
        assertThat(receiver.received()).hasSize(1000);
        assertThat(new HashSet<>(receiver.received().stream().map(Received::id).toList())).hasSize(1000);
        assertThat(get("/api/overview").at("/totals/delivered").asInt()).isEqualTo(1000);
    }

    @Test
    void sendsNothingToAnEndpointThatIsOff() {
        long id = addEndpoint(receiver, "*");
        exchange(HttpMethod.PATCH, "/api/endpoints/" + id, Map.of("enabled", false),
                HttpStatus.OK);

        sendEvent("order.created");

        assertThat(db.sql("select count(*) from deliveries").query(Integer.class).single()).isZero();
        assertThat(get("/api/endpoints").at("/0/health").asText()).isEqualTo("OFF");
    }

    @Test
    void explainsWhatIsWrongWithARequest() {
        JsonNode error = post("/api/events", Map.of("type", "has spaces", "data", Map.of()), HttpStatus.BAD_REQUEST);
        assertThat(error.get("detail").asText()).contains("type can use letters");

        error = post("/api/endpoints", Map.of("name", "X", "url", "ftp://example.com", "eventTypes",
                new String[] {"*"}), HttpStatus.BAD_REQUEST);
        assertThat(error.get("detail").asText()).contains("url must start with https://");

        assertThat(http.getForEntity("/api/deliveries/999999", String.class).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }
}
