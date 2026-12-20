package com.gadatiaamaan.steadyhook.event;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Something that happened, and who should hear about it depends on its type. Sending the same idempotency key again
 * returns the first event and delivers nothing new, which makes it safe to retry after a lost response.
 */
public record NewEvent(
        @NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9_.-]+",
                message = "can use letters, numbers, dots, dashes, and underscores") String type,
        @NotNull JsonNode data,
        @Size(min = 1, max = 200) String idempotencyKey) {
}
