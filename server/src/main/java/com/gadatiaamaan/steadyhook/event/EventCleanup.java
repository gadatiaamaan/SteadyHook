package com.gadatiaamaan.steadyhook.event;

import com.gadatiaamaan.steadyhook.config.SteadyHookProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes old events along with their deliveries and attempts, so the database doesn't grow forever. */
@Component
public class EventCleanup {

    private static final Logger log = LoggerFactory.getLogger(EventCleanup.class);

    private final JdbcClient db;
    private final SteadyHookProperties properties;

    public EventCleanup(JdbcClient db, SteadyHookProperties properties) {
        this.db = db;
        this.properties = properties;
    }

    /** Events that are still waiting to be delivered are kept, however old they are. */
    @Scheduled(fixedDelayString = "1h", initialDelayString = "1m")
    public void deleteOldEvents() {
        int deleted = db.sql("""
                        delete from events e
                        where e.created_at < now() - :keepSeconds * interval '1 second'
                          and not exists (select 1 from deliveries d
                                          where d.event_id = e.id and d.status in ('WAITING', 'QUEUED', 'SENDING'))
                        """)
                .param("keepSeconds", properties.keepEventsFor().toSeconds())
                .update();
        if (deleted > 0) {
            log.info("Deleted {} old events", deleted);
        }
    }
}
