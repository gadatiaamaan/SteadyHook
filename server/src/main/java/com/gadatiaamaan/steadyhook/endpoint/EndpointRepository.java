package com.gadatiaamaan.steadyhook.endpoint;

import com.gadatiaamaan.steadyhook.config.SteadyHookProperties;
import com.gadatiaamaan.steadyhook.endpoint.Endpoint.Health;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class EndpointRepository {

    private final JdbcClient db;
    private final SteadyHookProperties properties;

    public EndpointRepository(JdbcClient db, SteadyHookProperties properties) {
        this.db = db;
        this.properties = properties;
    }

    public List<Endpoint> findAll() {
        return db.sql("select * from endpoints order by id").query(this::toEndpoint).list();
    }

    public Optional<Endpoint> find(long id) {
        return db.sql("select * from endpoints where id = :id").param("id", id).query(this::toEndpoint).optional();
    }

    public Endpoint create(NewEndpoint endpoint, String secret) {
        return db.sql("""
                        insert into endpoints (name, url, event_types, secret)
                        values (:name, :url, :eventTypes, :secret)
                        returning *
                        """)
                .param("name", endpoint.name())
                .param("url", endpoint.url())
                .param("eventTypes", endpoint.eventTypes().toArray(String[]::new))
                .param("secret", secret)
                .query(this::toEndpoint)
                .single();
    }

    /** Switching an endpoint on or off also clears its failures, so it gets a fresh start. */
    public boolean setEnabled(long id, boolean enabled) {
        return db.sql("""
                        update endpoints set enabled = :enabled, consecutive_failures = 0, paused_until = null
                        where id = :id
                        """)
                .param("enabled", enabled)
                .param("id", id)
                .update() == 1;
    }

    public boolean delete(long id) {
        return db.sql("delete from endpoints where id = :id").param("id", id).update() == 1;
    }

    private Endpoint toEndpoint(ResultSet row, int rowNumber) throws SQLException {
        return new Endpoint(
                row.getLong("id"),
                row.getString("name"),
                row.getString("url"),
                List.of((String[]) row.getArray("event_types").getArray()),
                toHealth(row.getBoolean("enabled"), row.getInt("consecutive_failures")),
                toInstant(row, "paused_until"),
                toInstant(row, "created_at"));
    }

    private Health toHealth(boolean enabled, int consecutiveFailures) {
        if (!enabled) {
            return Health.OFF;
        }
        return consecutiveFailures >= properties.pause().afterFailures() ? Health.PAUSED : Health.HEALTHY;
    }

    private static Instant toInstant(ResultSet row, String column) throws SQLException {
        OffsetDateTime time = row.getObject(column, OffsetDateTime.class);
        return time == null ? null : time.toInstant();
    }
}
