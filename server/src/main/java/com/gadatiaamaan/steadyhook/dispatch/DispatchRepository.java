package com.gadatiaamaan.steadyhook.dispatch;

import com.gadatiaamaan.steadyhook.config.SteadyHookProperties;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Finds deliveries that are ready to send and reserves them. All times come from the database's clock. */
@Repository
public class DispatchRepository {

    private final JdbcClient db;
    private final SteadyHookProperties properties;

    public DispatchRepository(JdbcClient db, SteadyHookProperties properties) {
        this.db = db;
        this.properties = properties;
    }

    public List<Long> findReadyEndpoints() {
        return db.sql("""
                        select p.id from endpoints p
                        where p.enabled and (p.paused_until is null or p.paused_until <= now())
                          and exists (select 1 from deliveries d
                                      where d.endpoint_id = p.id and d.status = 'WAITING' and d.next_attempt_at <= now())
                        """)
                .query(Long.class)
                .list();
    }

    /**
     * Reserves as many deliveries as the endpoint has room for. The endpoint's row stays locked until this finishes,
     * so two servers can't both fill the same room. If another server has the lock, this one moves on.
     */
    @Transactional
    public List<DispatchedDelivery> reserveNext(long endpointId) {
        Optional<Integer> recentFailures = lockIfReady(endpointId);
        if (recentFailures.isEmpty()) {
            return List.of();
        }
        boolean checkingForRecovery = recentFailures.get() >= properties.pause().afterFailures();
        int limit = checkingForRecovery ? 1 : properties.sending().maxInProgressPerEndpoint();
        int room = limit - countInProgress(endpointId);
        return room > 0 ? reserve(endpointId, room) : List.of();
    }

    /** "No key update" still lets new events be saved for this endpoint while the row is locked. */
    private Optional<Integer> lockIfReady(long endpointId) {
        return db.sql("""
                        select consecutive_failures from endpoints
                        where id = :id and enabled and (paused_until is null or paused_until <= now())
                        for no key update skip locked
                        """)
                .param("id", endpointId)
                .query(Integer.class)
                .optional();
    }

    private int countInProgress(long endpointId) {
        return db.sql("select count(*) from deliveries where endpoint_id = :id and status in ('QUEUED', 'SENDING')")
                .param("id", endpointId)
                .query(Integer.class)
                .single();
    }

    /**
     * Collecting the IDs into an array makes PostgreSQL find them once and then update exactly those rows.
     * Written as "id in (select ...)", it can choose to go through the whole waiting line for every batch instead.
     */
    private List<DispatchedDelivery> reserve(long endpointId, int limit) {
        return db.sql("""
                        update deliveries
                        set status = 'QUEUED', dispatch_number = dispatch_number + 1,
                            lease_until = now() + :leaseMs * interval '1 millisecond'
                        where id = any (array(select id from deliveries
                                              where endpoint_id = :endpointId and status = 'WAITING'
                                                and next_attempt_at <= now()
                                              order by next_attempt_at, id
                                              limit :limit))
                        returning id, dispatch_number
                        """)
                .param("leaseMs", properties.sending().lease().toMillis())
                .param("endpointId", endpointId)
                .param("limit", limit)
                .query((row, rowNumber) -> new DispatchedDelivery(row.getLong("id"), row.getInt("dispatch_number")))
                .list();
    }

    /** Puts back deliveries whose server or Kafka message was lost. */
    public int releaseExpiredLeases() {
        return db.sql("""
                        update deliveries set status = 'WAITING', lease_until = null, next_attempt_at = now()
                        where status in ('QUEUED', 'SENDING') and lease_until < now()
                        """)
                .update();
    }
}
