package com.gadatiaamaan.steadyhook.sending;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WebhookSignerTest {

    /** The published example from the Standard Webhooks libraries. Its key is public and protects nothing. */
    @Test
    void matchesTheStandardWebhooksExample() {
        String exampleKey = "MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw";
        String signature = WebhookSigner.sign("whsec_" + exampleKey,
                "msg_p5jXN8AQM9LWM0D4loKWxJek", 1614265330, "{\"test\": 2432232314}");

        assertThat(signature).isEqualTo("v1,g0hM9SsE+OTPJTGt/tmIKtSyZlE3uFJELVlNIOLJ1OE=");
    }

    @Test
    void changesWhenAnyPartChanges() {
        String secret = WebhookSigner.newSecret();
        String original = WebhookSigner.sign(secret, "msg_1", 100, "{}");

        assertThat(WebhookSigner.sign(secret, "msg_2", 100, "{}")).isNotEqualTo(original);
        assertThat(WebhookSigner.sign(secret, "msg_1", 101, "{}")).isNotEqualTo(original);
        assertThat(WebhookSigner.sign(secret, "msg_1", 100, "[]")).isNotEqualTo(original);
        assertThat(WebhookSigner.sign(WebhookSigner.newSecret(), "msg_1", 100, "{}")).isNotEqualTo(original);
    }
}
