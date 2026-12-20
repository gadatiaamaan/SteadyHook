package com.gadatiaamaan.steadyhook.event;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves events together with one delivery for each interested endpoint, in a single transaction.
 * Once this returns, the dispatcher will find the work even if everything restarts.
 */
@Service
public class EventService {

    private static final int MAX_PAYLOAD_CHARACTERS = 64 * 1024;

    private final JdbcClient db;

    public EventService(JdbcClient db) {
        this.db = db;
    }

    @Transactional
    public List<AcceptedEvent> accept(List<NewEvent> events) {
        List<AcceptedEvent> accepted = new ArrayList<>(events.size());
        for (NewEvent event : events) {
            accepted.add(save(event));
        }
        Long[] newIds = accepted.stream().filter(event -> !event.duplicate()).map(AcceptedEvent::id).toArray(Long[]::new);
        createDeliveries(newIds);
        return accepted;
    }

    private AcceptedEvent save(NewEvent event) {
        String payload = event.data().toString();
        if (payload.length() > MAX_PAYLOAD_CHARACTERS) {
            throw new IllegalArgumentException("data can be up to 64 KB for each event");
        }
        Optional<Long> newId = db.sql("""
                        insert into events (type, payload, idempotency_key) values (:type, :payload, :key)
                        on conflict (idempotency_key) do nothing
                        returning id
                        """)
                .param("type", event.type())
                .param("payload", payload)
                .param("key", event.idempotencyKey())
                .query(Long.class)
                .optional();
        return newId.map(id -> new AcceptedEvent(id, false))
                .orElseGet(() -> new AcceptedEvent(findByKey(event.idempotencyKey()), true));
    }

    private long findByKey(String idempotencyKey) {
        return db.sql("select id from events where idempotency_key = :key")
                .param("key", idempotencyKey)
                .query(Long.class)
                .single();
    }

    private void createDeliveries(Long[] eventIds) {
        db.sql("""
                        insert into deliveries (event_id, endpoint_id)
                        select e.id, p.id
                        from events e
                        join endpoints p on e.type = any (p.event_types) or '*' = any (p.event_types)
                        where e.id = any (:eventIds) and p.enabled
                        order by e.id, p.id
                        """)
                .param("eventIds", eventIds)
                .update();
    }
}
