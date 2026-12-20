package com.gadatiaamaan.steadyhook.delivery;

import com.fasterxml.jackson.annotation.JsonRawValue;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/deliveries")
public class DeliveryController {

    private static final int PAGE_SIZE = 25;

    private final DeliveryRepository deliveries;

    public DeliveryController(DeliveryRepository deliveries) {
        this.deliveries = deliveries;
    }

    public record DeliveryDetails(Delivery delivery, @JsonRawValue String payload, List<Attempt> history) {
    }

    public record RetryCount(int retried) {
    }

    @GetMapping
    List<Delivery> list(
            @RequestParam(required = false) DeliveryStatus status,
            @RequestParam(required = false) Long endpointId,
            @RequestParam(required = false) Long before) {
        return deliveries.find(status, endpointId, before, PAGE_SIZE);
    }

    @GetMapping("/{id}")
    DeliveryDetails details(@PathVariable long id) {
        Delivery delivery = require(id);
        return new DeliveryDetails(delivery, deliveries.findPayload(delivery.eventId()), deliveries.findAttempts(id));
    }

    @PostMapping("/{id}/retry")
    Delivery retry(@PathVariable long id) {
        require(id);
        if (deliveries.retryFailed(id, null) == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only failed deliveries can be sent again");
        }
        return require(id);
    }

    @PostMapping("/retry-failed")
    RetryCount retryAllFailed(@RequestParam(required = false) Long endpointId) {
        return new RetryCount(deliveries.retryFailed(null, endpointId));
    }

    private Delivery require(long id) {
        return deliveries.find(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Delivery not found"));
    }
}
