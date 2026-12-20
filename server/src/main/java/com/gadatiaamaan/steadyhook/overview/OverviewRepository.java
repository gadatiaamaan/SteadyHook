package com.gadatiaamaan.steadyhook.overview;

import com.gadatiaamaan.steadyhook.overview.Overview.DeliveryCounts;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class OverviewRepository {

    private static final int CHART_SECONDS = 60;

    private final JdbcClient db;

    public OverviewRepository(JdbcClient db) {
        this.db = db;
    }

    public Map<Long, DeliveryCounts> countByEndpoint() {
        Map<Long, DeliveryCounts> counts = new HashMap<>();
        db.sql("""
                        select endpoint_id,
                               count(*) filter (where status = 'WAITING') as waiting,
                               count(*) filter (where status in ('QUEUED', 'SENDING')) as sending,
                               count(*) filter (where status = 'DELIVERED') as delivered,
                               count(*) filter (where status = 'FAILED') as failed
                        from deliveries
                        group by endpoint_id
                        """)
                .query(row -> {
                    counts.put(row.getLong("endpoint_id"), new DeliveryCounts(row.getLong("waiting"),
                            row.getLong("sending"), row.getLong("delivered"), row.getLong("failed")));
                });
        return counts;
    }

    /** One number for each of the last 60 full seconds, oldest first. The current second is still filling up. */
    public List<Integer> countDeliveredPerSecond() {
        return db.sql("""
                        select count(d.id)
                        from generate_series(date_trunc('second', now()) - :seconds * interval '1 second',
                                             date_trunc('second', now()) - interval '1 second',
                                             interval '1 second') as second
                        left join deliveries d on d.status = 'DELIVERED'
                            and d.completed_at >= second and d.completed_at < second + interval '1 second'
                        group by second
                        order by second
                        """)
                .param("seconds", CHART_SECONDS)
                .query(Integer.class)
                .list();
    }
}
