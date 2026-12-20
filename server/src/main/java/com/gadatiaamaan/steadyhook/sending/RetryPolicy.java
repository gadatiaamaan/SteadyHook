package com.gadatiaamaan.steadyhook.sending;

import com.gadatiaamaan.steadyhook.config.SteadyHookProperties;
import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Decides when a failed delivery is tried again. The delay doubles after each attempt, up to a maximum,
 * and then loses up to half at random so deliveries that failed together don't all come back together.
 */
@Component
public class RetryPolicy {

    private final SteadyHookProperties.Retry settings;
    private final DoubleSupplier random;

    @Autowired
    public RetryPolicy(SteadyHookProperties properties) {
        this(properties.retry(), () -> ThreadLocalRandom.current().nextDouble());
    }

    RetryPolicy(SteadyHookProperties.Retry settings, DoubleSupplier random) {
        this.settings = settings;
        this.random = random;
    }

    public boolean canRetryAfter(int attemptsMade) {
        return attemptsMade < settings.maxAttempts();
    }

    public Duration delayAfter(int attemptsMade) {
        double doubled = settings.firstDelay().toMillis() * Math.pow(2, attemptsMade - 1);
        double longest = Math.min(doubled, settings.maxDelay().toMillis());
        return Duration.ofMillis(Math.round(longest * (0.5 + random.getAsDouble() / 2)));
    }
}
