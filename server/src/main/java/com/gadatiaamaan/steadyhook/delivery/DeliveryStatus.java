package com.gadatiaamaan.steadyhook.delivery;

import java.util.List;

/** The stages shown to users. QUEUED is an internal step, so it counts as sending. */
public enum DeliveryStatus {
    WAITING("WAITING"),
    SENDING("QUEUED", "SENDING"),
    DELIVERED("DELIVERED"),
    FAILED("FAILED");

    private final List<String> storedAs;

    DeliveryStatus(String... storedAs) {
        this.storedAs = List.of(storedAs);
    }

    public String[] storedValues() {
        return storedAs.toArray(String[]::new);
    }

    public static DeliveryStatus fromStored(String value) {
        return value.equals("QUEUED") ? SENDING : valueOf(value);
    }
}
