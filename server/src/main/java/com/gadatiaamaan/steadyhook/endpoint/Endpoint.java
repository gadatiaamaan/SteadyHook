package com.gadatiaamaan.steadyhook.endpoint;

import java.time.Instant;
import java.util.List;

/** An address that receives events. The signing secret is left out, because it is only shown once. */
public record Endpoint(
        long id,
        String name,
        String url,
        List<String> eventTypes,
        Health health,
        Instant pausedUntil,
        Instant createdAt) {

    public enum Health {
        /** Deliveries are going through. */
        HEALTHY,
        /** Too many failures in a row. Sending is on hold, apart from one request at a time to check for recovery. */
        PAUSED,
        /** Switched off by the user. */
        OFF
    }
}
