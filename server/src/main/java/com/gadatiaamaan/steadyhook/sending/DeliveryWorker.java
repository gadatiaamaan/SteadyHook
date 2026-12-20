package com.gadatiaamaan.steadyhook.sending;

import com.gadatiaamaan.steadyhook.config.KafkaConfig;
import com.gadatiaamaan.steadyhook.config.SteadyHookProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Takes deliveries from Kafka and sends them, each on its own virtual thread.
 *
 * <p>Kafka considers a message done as soon as a thread has it, not when the request finishes. That keeps one slow
 * receiver from holding up everything behind it. If the server dies first, the delivery's lease runs out
 * and the dispatcher sends it again.
 */
@Component
public class DeliveryWorker {

    private static final Logger log = LoggerFactory.getLogger(DeliveryWorker.class);

    private final SendingRepository repository;
    private final WebhookClient client;
    private final MeterRegistry metrics;
    private final Timer timeToDeliver;
    private final Semaphore freeSlots;
    private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();

    public DeliveryWorker(SendingRepository repository, WebhookClient client, MeterRegistry metrics,
            SteadyHookProperties properties) {
        this.repository = repository;
        this.client = client;
        this.metrics = metrics;
        this.freeSlots = new Semaphore(properties.sending().maxInProgressPerServer());
        this.timeToDeliver = Timer.builder("steadyhook.time.to.deliver")
                .description("Time from accepting an event to delivering it")
                .publishPercentileHistogram()
                .maximumExpectedValue(Duration.ofMinutes(10))
                .register(metrics);
    }

    @KafkaListener(topics = KafkaConfig.DELIVERIES_TOPIC)
    void receive(ConsumerRecord<Long, Integer> message) throws InterruptedException {
        // Waiting here stops this server from reading more than it can handle.
        freeSlots.acquire();
        try {
            threads.execute(() -> {
                try {
                    deliver(message.key(), message.value());
                } finally {
                    freeSlots.release();
                }
            });
        } catch (RuntimeException e) {
            freeSlots.release();
            throw e;
        }
    }

    void deliver(long deliveryId, int dispatchNumber) {
        try {
            repository.claim(deliveryId, dispatchNumber).ifPresent(this::sendAndSave);
        } catch (RuntimeException e) {
            log.error("Delivery {} was interrupted, and will be sent again when its lease ends", deliveryId, e);
        }
    }

    private void sendAndSave(ClaimedDelivery delivery) {
        SendResult result = client.send(delivery);
        if (!repository.saveResult(delivery, result)) {
            log.warn("Ignored a late result for delivery {}", delivery.id());
            return;
        }
        metrics.timer("steadyhook.attempts", "outcome", result.succeeded() ? "success" : "failure")
                .record(Duration.ofMillis(result.durationMs()));
        if (result.succeeded()) {
            timeToDeliver.record(Duration.between(delivery.createdAt(), Instant.now()));
        }
    }

    /** Lets requests that have already started finish. Each one has a time limit, so this can't take long. */
    @PreDestroy
    void finish() {
        threads.close();
    }
}
