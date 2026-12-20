package com.gadatiaamaan.steadyhook.sending;

import java.time.Instant;

/** Everything a worker needs to send one delivery. */
public record ClaimedDelivery(
        long id,
        int dispatchNumber,
        int attemptsMade,
        Instant createdAt,
        long endpointId,
        String url,
        String secret,
        String eventType,
        String payload,
        Instant eventCreatedAt) {

    /** Stays the same on every attempt, so receivers can spot a repeat. */
    public String messageId() {
        return "msg_" + id;
    }
}
