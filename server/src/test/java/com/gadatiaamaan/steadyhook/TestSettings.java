package com.gadatiaamaan.steadyhook;

import com.gadatiaamaan.steadyhook.config.SteadyHookProperties;
import com.gadatiaamaan.steadyhook.config.SteadyHookProperties.Pause;
import com.gadatiaamaan.steadyhook.config.SteadyHookProperties.Retry;
import com.gadatiaamaan.steadyhook.config.SteadyHookProperties.Sending;
import java.time.Duration;

/** Settings for unit tests that don't start the whole application. */
public final class TestSettings {

    private TestSettings() {
    }

    public static SteadyHookProperties withPrivateNetworks(boolean allowed) {
        return create(allowed, "");
    }

    public static SteadyHookProperties withApiKey(String apiKey) {
        return create(false, apiKey);
    }

    private static SteadyHookProperties create(boolean allowPrivateNetworks, String apiKey) {
        return new SteadyHookProperties(apiKey, allowPrivateNetworks, Duration.ofDays(30),
                new Sending(10, 10, Duration.ofSeconds(1), Duration.ofSeconds(2)),
                new Retry(3, Duration.ofSeconds(1), Duration.ofSeconds(10)),
                new Pause(5, Duration.ofSeconds(1)));
    }
}
