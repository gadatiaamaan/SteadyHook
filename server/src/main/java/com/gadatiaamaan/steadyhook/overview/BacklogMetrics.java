package com.gadatiaamaan.steadyhook.overview;

import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Publishes how much work is waiting and how much has failed, for Prometheus to collect. */
@Component
public class BacklogMetrics {

    private final JdbcClient db;
    private final AtomicLong waiting;
    private final AtomicLong failed;

    public BacklogMetrics(JdbcClient db, MeterRegistry metrics) {
        this.db = db;
        this.waiting = metrics.gauge("steadyhook.deliveries.waiting", new AtomicLong());
        this.failed = metrics.gauge("steadyhook.deliveries.failed", new AtomicLong());
    }

    @Scheduled(fixedDelayString = "5s")
    void update() {
        waiting.set(count("WAITING"));
        failed.set(count("FAILED"));
    }

    private long count(String status) {
        return db.sql("select count(*) from deliveries where status = '" + status + "'").query(Long.class).single();
    }
}
