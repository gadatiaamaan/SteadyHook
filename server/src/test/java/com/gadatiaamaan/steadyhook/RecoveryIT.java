package com.gadatiaamaan.steadyhook;

import static org.assertj.core.api.Assertions.assertThat;

import com.gadatiaamaan.steadyhook.config.KafkaConfig;
import com.gadatiaamaan.steadyhook.event.EventCleanup;
import com.gadatiaamaan.steadyhook.sending.ClaimedDelivery;
import com.gadatiaamaan.steadyhook.sending.SendResult;
import com.gadatiaamaan.steadyhook.sending.SendingRepository;
import java.time.Duration;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;

/** What happens when something breaks: a receiver, a server, or a message. */
class RecoveryIT extends IntegrationTest {

    @Autowired
    SendingRepository sending;

    @Autowired
    KafkaTemplate<Long, Integer> kafka;

    @Autowired
    EventCleanup cleanup;

    @Test
    void pausesABrokenReceiverAndCatchesUpWhenItRecovers() {
        addEndpoint(receiver, "*");
        receiver.replyWith(FakeReceiver.status(503));
        sendEvents("order.created", 200);

        waitUntil(() -> assertThat(get("/api/endpoints").at("/0/health").asText()).isEqualTo("PAUSED"));
        waitUntil(() -> assertThat(count("WAITING")).isGreaterThanOrEqualTo(180));
        // At most 10 were in progress when it paused. After that, only single checks get through.
        assertThat(receiver.received().size()).isLessThan(30);

        receiver.replyWith(FakeReceiver.status(200));

        waitUntil(() -> assertThat(count("DELIVERED") + count("FAILED")).isEqualTo(200));
        assertThat(count("DELIVERED")).isGreaterThan(180);
        assertThat(get("/api/endpoints").at("/0/health").asText()).isEqualTo("HEALTHY");
    }

    @Test
    void keepsDeliveringToOthersWhileOneReceiverHangs() {
        try (FakeReceiver hanging = new FakeReceiver()) {
            hanging.replyWith(exchange -> {
                try {
                    Thread.sleep(5_000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            addEndpoint(hanging, "*");
            addEndpoint(receiver, "*");

            sendEvents("order.created", 200);

            Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> receiver.received().size() == 200);
            assertThat(hanging.received().size()).isLessThan(30);
        }
    }

    @Test
    void doesNotPauseAReceiverThatOnlyRejectsMessages() {
        addEndpoint(receiver, "*");
        receiver.replyWith(FakeReceiver.status(400));

        sendEvents("order.created", 10);

        waitUntil(() -> assertThat(count("FAILED")).isEqualTo(10));
        assertThat(get("/api/endpoints").at("/0/health").asText()).isEqualTo("HEALTHY");
    }

    /** Leaves the database as it would be if the server died in the middle of a request. */
    @Test
    void sendsAgainWhenAServerDiesMidRequest() {
        long deliveryId = createUnsentDelivery();
        db.sql("""
                        update deliveries set status = 'SENDING', dispatch_number = 1,
                            lease_until = now() + interval '1 second' where id = ?
                        """).param(deliveryId).update();

        waitUntil(() -> assertThat(count("DELIVERED")).isEqualTo(1));
        assertThat(receiver.received()).hasSize(1);
    }

    @Test
    void ignoresAResultThatArrivesAfterTheLeaseEnded() {
        long deliveryId = createUnsentDelivery();
        db.sql("""
                        update deliveries set status = 'QUEUED', dispatch_number = 1,
                            lease_until = now() + interval '1 minute' where id = ?
                        """).param(deliveryId).update();
        ClaimedDelivery slowWorker = sending.claim(deliveryId, 1).orElseThrow();
        db.sql("update deliveries set lease_until = now() - interval '1 second' where id = ?")
                .param(deliveryId).update();
        waitUntil(() -> assertThat(count("DELIVERED")).isEqualTo(1));

        boolean saved = sending.saveResult(slowWorker, new SendResult(500, null, null, 10));

        assertThat(saved).isFalse();
        assertThat(count("DELIVERED")).isEqualTo(1);
    }

    @Test
    void ignoresRepeatedKafkaMessages() {
        addEndpoint(receiver, "*");
        sendEvent("order.created");
        waitUntil(() -> assertThat(count("DELIVERED")).isEqualTo(1));
        long id = db.sql("select id from deliveries").query(Long.class).single();

        kafka.send(KafkaConfig.DELIVERIES_TOPIC, id, 1);
        sendEvent("order.created");

        waitUntil(() -> assertThat(count("DELIVERED")).isEqualTo(2));
        Awaitility.await().during(Duration.ofMillis(500)).until(() -> receiver.received().size() == 2);
    }

    @Test
    void deletesOldEventsButKeepsUnfinishedOnes() {
        long unfinished = createUnsentDelivery();
        db.sql("insert into events (type, payload) values ('done', '{}')").update();
        db.sql("insert into events (type, payload, created_at) values ('old', '{}', now() - interval '31 days')")
                .update();
        db.sql("update events set created_at = now() - interval '31 days' where type = 'unsent'").update();

        cleanup.deleteOldEvents();

        assertThat(db.sql("select type from events order by type").query(String.class).list())
                .containsExactly("done", "unsent");
        assertThat(unfinished).isPositive();
    }

    /** A delivery that isn't due for an hour, so the dispatcher leaves it alone until a test changes it. */
    private long createUnsentDelivery() {
        long endpointId = addEndpoint(receiver, "nothing");
        return db.sql("""
                        with event as (insert into events (type, payload) values ('unsent', '{}') returning id)
                        insert into deliveries (event_id, endpoint_id, next_attempt_at)
                        select id, ?, now() + interval '1 hour' from event returning id
                        """)
                .param(endpointId).query(Long.class).single();
    }
}
