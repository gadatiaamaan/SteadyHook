package com.gadatiaamaan.steadyhook.event;

/** The event's ID, and whether its idempotency key had been used before. */
public record AcceptedEvent(long id, boolean duplicate) {
}
