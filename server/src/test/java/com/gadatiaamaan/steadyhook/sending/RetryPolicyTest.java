package com.gadatiaamaan.steadyhook.sending;

import static org.assertj.core.api.Assertions.assertThat;

import com.gadatiaamaan.steadyhook.config.SteadyHookProperties.Retry;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class RetryPolicyTest {

    private static final Retry SETTINGS = new Retry(4, Duration.ofSeconds(10), Duration.ofSeconds(60));

    private final RetryPolicy longestDelays = new RetryPolicy(SETTINGS, () -> 1.0);
    private final RetryPolicy shortestDelays = new RetryPolicy(SETTINGS, () -> 0.0);

    @Test
    void doublesTheDelayUpToTheMaximum() {
        assertThat(longestDelays.delayAfter(1)).isEqualTo(Duration.ofSeconds(10));
        assertThat(longestDelays.delayAfter(2)).isEqualTo(Duration.ofSeconds(20));
        assertThat(longestDelays.delayAfter(3)).isEqualTo(Duration.ofSeconds(40));
        assertThat(longestDelays.delayAfter(4)).isEqualTo(Duration.ofSeconds(60));
    }

    @Test
    void neverShortensTheDelayByMoreThanHalf() {
        assertThat(shortestDelays.delayAfter(1)).isEqualTo(Duration.ofSeconds(5));
        assertThat(shortestDelays.delayAfter(4)).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void staysAtTheMaximumAfterManyAttempts() {
        assertThat(longestDelays.delayAfter(5_000)).isEqualTo(Duration.ofSeconds(60));
    }

    @Test
    void stopsAfterTheLastAttempt() {
        assertThat(longestDelays.canRetryAfter(3)).isTrue();
        assertThat(longestDelays.canRetryAfter(4)).isFalse();
    }
}
