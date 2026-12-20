package com.gadatiaamaan.steadyhook.delivery;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class DeliveryRepository {

    private static final String SELECT_DELIVERY = """
            select d.*, e.type as event_type, p.name as endpoint_name
            from deliveries d
            join events e on e.id = d.event_id
            join endpoints p on p.id = d.endpoint_id
            """;

    private final JdbcClient db;

    public DeliveryRepository(JdbcClient db) {
        this.db = db;
    }

    /**
     * The newest deliveries first. To get the next page, pass the last ID from this one:
     * unlike page numbers, that stays correct while new deliveries keep arriving.
     */
    public List<Delivery> find(DeliveryStatus status, Long endpointId, Long beforeId, int limit) {
        return db.sql(SELECT_DELIVERY + """
                        where (:anyStatus or d.status = any (:statuses))
                          and (:endpointId::bigint is null or d.endpoint_id = :endpointId)
                          and (:beforeId::bigint is null or d.id < :beforeId)
                        order by d.id desc
                        limit :limit
                        """)
                .param("anyStatus", status == null)
                .param("statuses", status == null ? new String[0] : status.storedValues())
                .param("endpointId", endpointId)
                .param("beforeId", beforeId)
                .param("limit", limit)
                .query(DeliveryRepository::toDelivery)
                .list();
    }

    public Optional<Delivery> find(long id) {
        return db.sql(SELECT_DELIVERY + "where d.id = :id")
                .param("id", id)
                .query(DeliveryRepository::toDelivery)
                .optional();
    }

    public String findPayload(long eventId) {
        return db.sql("select payload from events where id = :id").param("id", eventId).query(String.class).single();
    }

    public List<Attempt> findAttempts(long deliveryId) {
        return db.sql("select * from attempts where delivery_id = :id order by id")
                .param("id", deliveryId)
                .query((row, rowNumber) -> new Attempt(
                        row.getObject("status_code", Integer.class),
                        row.getString("error"),
                        row.getString("response_body"),
                        row.getInt("duration_ms"),
                        toInstant(row, "attempted_at")))
                .list();
    }

    /** Gives failed deliveries a full new set of attempts. Their earlier attempts stay in the history. */
    public int retryFailed(Long deliveryId, Long endpointId) {
        return db.sql("""
                        update deliveries
                        set status = 'WAITING', attempts = 0, next_attempt_at = now(), completed_at = null
                        where status = 'FAILED'
                          and (:deliveryId::bigint is null or id = :deliveryId)
                          and (:endpointId::bigint is null or endpoint_id = :endpointId)
                        """)
                .param("deliveryId", deliveryId)
                .param("endpointId", endpointId)
                .update();
    }

    private static Delivery toDelivery(ResultSet row, int rowNumber) throws SQLException {
        return new Delivery(
                row.getLong("id"),
                row.getLong("event_id"),
                row.getString("event_type"),
                row.getLong("endpoint_id"),
                row.getString("endpoint_name"),
                DeliveryStatus.fromStored(row.getString("status")),
                row.getInt("attempts"),
                toInstant(row, "created_at"),
                toInstant(row, "next_attempt_at"),
                toInstant(row, "completed_at"));
    }

    private static Instant toInstant(ResultSet row, String column) throws SQLException {
        OffsetDateTime time = row.getObject(column, OffsetDateTime.class);
        return time == null ? null : time.toInstant();
    }
}
