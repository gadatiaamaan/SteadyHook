package com.gadatiaamaan.steadyhook.delivery;

import java.time.Instant;

/** One event on its way to one endpoint. */
public record Delivery(
        long id,
        long eventId,
        String eventType,
        long endpointId,
        String endpointName,
        DeliveryStatus status,
        int attempts,
        Instant createdAt,
        Instant nextAttemptAt,
        Instant completedAt) {
}
