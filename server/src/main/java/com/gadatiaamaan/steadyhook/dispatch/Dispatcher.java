package com.gadatiaamaan.steadyhook.dispatch;

import com.gadatiaamaan.steadyhook.config.KafkaConfig;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Moves deliveries from the database to Kafka when they are due. New events, retries, and recovered work
 * all take this one path.
 *
 * <p>The database is updated first. If the server dies before Kafka gets the message, the lease runs out
 * and the delivery is sent again, so a crash can delay a delivery but never lose it.
 */
@Component
public class Dispatcher {

    private static final Logger log = LoggerFactory.getLogger(Dispatcher.class);

    private final DispatchRepository repository;
    private final KafkaTemplate<Long, Integer> kafka;

    public Dispatcher(DispatchRepository repository, KafkaTemplate<Long, Integer> kafka) {
        this.repository = repository;
        this.kafka = kafka;
    }

    @Scheduled(fixedDelayString = "${steadyhook.dispatch-every:50ms}")
    void dispatchDueDeliveries() {
        for (long endpointId : repository.findReadyEndpoints()) {
            publish(repository.reserveNext(endpointId));
        }
    }

    @Scheduled(fixedDelayString = "${steadyhook.check-leases-every:1s}")
    void recoverLostDeliveries() {
        int recovered = repository.releaseExpiredLeases();
        if (recovered > 0) {
            log.warn("Put back {} deliveries that were never finished", recovered);
        }
    }

    private void publish(List<DispatchedDelivery> deliveries) {
        try {
            for (DispatchedDelivery delivery : deliveries) {
                kafka.send(KafkaConfig.DELIVERIES_TOPIC, delivery.id(), delivery.dispatchNumber());
            }
        } catch (KafkaException e) {
            log.warn("Kafka is unavailable. Reserved deliveries will be sent when their leases end.", e);
        }
    }
}
