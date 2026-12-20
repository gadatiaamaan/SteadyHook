package com.gadatiaamaan.steadyhook.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Settings from application.yml. docs/SETUP.md explains what each one does. */
@Validated
@ConfigurationProperties("steadyhook")
public record SteadyHookProperties(
        String apiKey,
        boolean allowPrivateNetworks,
        @NotNull Duration keepEventsFor,
        @Valid @NotNull Sending sending,
        @Valid @NotNull Retry retry,
        @Valid @NotNull Pause pause) {

    public record Sending(
            @Min(1) int maxInProgressPerEndpoint,
            @Min(1) int maxInProgressPerServer,
            @NotNull Duration requestTimeout,
            @NotNull Duration lease) {

        /** A lease that ends during a slow request would cause the same delivery to be sent twice. */
        @AssertTrue(message = "lease must be at least twice as long as request-timeout")
        public boolean isLeaseLongEnough() {
            return lease.compareTo(requestTimeout.multipliedBy(2)) >= 0;
        }
    }

    public record Retry(@Min(1) int maxAttempts, @NotNull Duration firstDelay, @NotNull Duration maxDelay) {
    }

    public record Pause(@Min(1) int afterFailures, @NotNull Duration duration) {
    }
}
