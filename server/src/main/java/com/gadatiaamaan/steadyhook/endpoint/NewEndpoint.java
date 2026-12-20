package com.gadatiaamaan.steadyhook.endpoint;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The event type "*" subscribes to everything. */
public record NewEndpoint(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 2000) String url,
        @NotEmpty @Size(max = 50) List<@NotBlank @Size(max = 100) @Pattern(regexp = "\\*|[A-Za-z0-9_.-]+",
                message = "can use letters, numbers, dots, dashes, and underscores") String> eventTypes) {
}
