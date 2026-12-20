package com.gadatiaamaan.steadyhook.sending;

import com.gadatiaamaan.steadyhook.config.SteadyHookProperties;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** The worker's side of the database: take a delivery, then save how it went. */
@Repository
public class SendingRepository {

    private final JdbcClient db;
    private final SteadyHookProperties properties;
    private final RetryPolicy retryPolicy;

    public SendingRepository(JdbcClient db, SteadyHookProperties properties, RetryPolicy retryPolicy) {
        this.db = db;
        this.properties = properties;
        this.retryPolicy = retryPolicy;
    }

    /**
     * Marks the delivery as being sent, and restarts its lease. Returns nothing if the Kafka message is a repeat
     * or out of date, because then the delivery is no longer QUEUED under that dispatch number.
     */
    public Optional<ClaimedDelivery> claim(long deliveryId, int dispatchNumber) {
        return db.sql("""
                        update deliveries d
                        set status = 'SENDING', lease_until = now() + :leaseMs * interval '1 millisecond'
                        from events e, endpoints p
                        where d.id = :id and d.dispatch_number = :dispatchNumber and d.status = 'QUEUED'
                          and e.id = d.event_id and p.id = d.endpoint_id
                        returning d.id, d.dispatch_number, d.attempts, d.created_at, d.endpoint_id, p.url, p.secret,
                                  e.type, e.payload, e.created_at as event_created_at
                        """)
                .param("leaseMs", properties.sending().lease().toMillis())
                .param("id", deliveryId)
                .param("dispatchNumber", dispatchNumber)
                .query(SendingRepository::toClaimedDelivery)
                .optional();
    }

    /** Returns false if the lease ran out and the delivery has moved on, in which case nothing is saved. */
    @Transactional
    public boolean saveResult(ClaimedDelivery delivery, SendResult result) {
        int attemptsMade = delivery.attemptsMade() + 1;
        boolean saved = result.succeeded() ? markDelivered(delivery, attemptsMade)
                : retryPolicy.canRetryAfter(attemptsMade) ? scheduleRetry(delivery, attemptsMade)
                : markFailed(delivery, attemptsMade);
        if (!saved) {
            return false;
        }
        saveAttempt(delivery.id(), result);
        updateEndpointHealth(delivery.endpointId(), result);
        return true;
    }

    private boolean markDelivered(ClaimedDelivery delivery, int attemptsMade) {
        return finish(delivery, attemptsMade, "DELIVERED");
    }

    private boolean markFailed(ClaimedDelivery delivery, int attemptsMade) {
        return finish(delivery, attemptsMade, "FAILED");
    }

    private boolean finish(ClaimedDelivery delivery, int attemptsMade, String status) {
        return db.sql("""
                        update deliveries
                        set status = :status, attempts = :attempts, lease_until = null, completed_at = now()
                        where id = :id and dispatch_number = :dispatchNumber and status = 'SENDING'
                        """)
                .param("status", status)
                .param("attempts", attemptsMade)
                .param("id", delivery.id())
                .param("dispatchNumber", delivery.dispatchNumber())
                .update() == 1;
    }

    private boolean scheduleRetry(ClaimedDelivery delivery, int attemptsMade) {
        Duration delay = retryPolicy.delayAfter(attemptsMade);
        return db.sql("""
                        update deliveries
                        set status = 'WAITING', attempts = :attempts, lease_until = null,
                            next_attempt_at = now() + :delayMs * interval '1 millisecond'
                        where id = :id and dispatch_number = :dispatchNumber and status = 'SENDING'
                        """)
                .param("attempts", attemptsMade)
                .param("delayMs", delay.toMillis())
                .param("id", delivery.id())
                .param("dispatchNumber", delivery.dispatchNumber())
                .update() == 1;
    }

    private void saveAttempt(long deliveryId, SendResult result) {
        db.sql("""
                        insert into attempts (delivery_id, status_code, error, response_body, duration_ms)
                        values (:deliveryId, :statusCode, :error, :responseBody, :durationMs)
                        """)
                .param("deliveryId", deliveryId)
                .param("statusCode", result.statusCode())
                .param("error", result.error())
                .param("responseBody", result.responseBody())
                .param("durationMs", result.durationMs())
                .update();
    }

    private void updateEndpointHealth(long endpointId, SendResult result) {
        if (result.receiverIsStruggling()) {
            countFailure(endpointId);
        } else {
            clearFailures(endpointId);
        }
    }

    /** Enough failures in a row pause the endpoint. The dispatcher then lets one delivery through to check on it. */
    private void countFailure(long endpointId) {
        db.sql("""
                        update endpoints
                        set consecutive_failures = consecutive_failures + 1,
                            paused_until = case when consecutive_failures + 1 >= :afterFailures
                                                then now() + :pauseMs * interval '1 millisecond' end
                        where id = :id
                        """)
                .param("afterFailures", properties.pause().afterFailures())
                .param("pauseMs", properties.pause().duration().toMillis())
                .param("id", endpointId)
                .update();
    }

    /** Matches no row for a healthy endpoint, so normal traffic doesn't compete to update the same one. */
    private void clearFailures(long endpointId) {
        db.sql("""
                        update endpoints set consecutive_failures = 0, paused_until = null
                        where id = :id and consecutive_failures > 0
                        """)
                .param("id", endpointId)
                .update();
    }

    private static ClaimedDelivery toClaimedDelivery(ResultSet row, int rowNumber) throws SQLException {
        return new ClaimedDelivery(
                row.getLong("id"),
                row.getInt("dispatch_number"),
                row.getInt("attempts"),
                toInstant(row, "created_at"),
                row.getLong("endpoint_id"),
                row.getString("url"),
                row.getString("secret"),
                row.getString("type"),
                row.getString("payload"),
                toInstant(row, "event_created_at"));
    }

    private static Instant toInstant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }
}
