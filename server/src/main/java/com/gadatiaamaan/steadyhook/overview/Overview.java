package com.gadatiaamaan.steadyhook.overview;

import com.gadatiaamaan.steadyhook.endpoint.Endpoint;
import java.util.List;

/** Everything the dashboard shows at a glance. */
public record Overview(
        DeliveryCounts totals,
        List<EndpointOverview> endpoints,
        List<Integer> deliveredPerSecond) {

    public record DeliveryCounts(long waiting, long sending, long delivered, long failed) {

        static final DeliveryCounts NONE = new DeliveryCounts(0, 0, 0, 0);

        DeliveryCounts plus(DeliveryCounts other) {
            return new DeliveryCounts(waiting + other.waiting, sending + other.sending,
                    delivered + other.delivered, failed + other.failed);
        }
    }

    public record EndpointOverview(Endpoint endpoint, DeliveryCounts counts) {
    }
}
