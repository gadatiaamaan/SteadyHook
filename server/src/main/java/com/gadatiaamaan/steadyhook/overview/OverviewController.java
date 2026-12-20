package com.gadatiaamaan.steadyhook.overview;

import com.gadatiaamaan.steadyhook.endpoint.EndpointRepository;
import com.gadatiaamaan.steadyhook.overview.Overview.DeliveryCounts;
import com.gadatiaamaan.steadyhook.overview.Overview.EndpointOverview;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class OverviewController {

    private final EndpointRepository endpoints;
    private final OverviewRepository overview;

    public OverviewController(EndpointRepository endpoints, OverviewRepository overview) {
        this.endpoints = endpoints;
        this.overview = overview;
    }

    @GetMapping("/api/overview")
    Overview show() {
        Map<Long, DeliveryCounts> counts = overview.countByEndpoint();
        List<EndpointOverview> rows = endpoints.findAll().stream()
                .map(endpoint -> new EndpointOverview(endpoint,
                        counts.getOrDefault(endpoint.id(), DeliveryCounts.NONE)))
                .toList();
        DeliveryCounts totals = rows.stream().map(EndpointOverview::counts)
                .reduce(DeliveryCounts.NONE, DeliveryCounts::plus);
        return new Overview(totals, rows, overview.countDeliveredPerSecond());
    }
}
