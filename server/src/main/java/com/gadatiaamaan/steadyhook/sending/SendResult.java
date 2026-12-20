package com.gadatiaamaan.steadyhook.sending;

/**
 * What happened when a webhook was sent. When no response arrived, the status code is null and the error says why.
 */
public record SendResult(Integer statusCode, String error, String responseBody, int durationMs) {

    private static final int TOO_MANY_REQUESTS = 429;

    public boolean succeeded() {
        return statusCode != null && statusCode >= 200 && statusCode < 300;
    }

    /**
     * Whether the receiver itself seems to be in trouble. Most 4xx responses mean it is running but didn't like
     * this one message, which is no reason to hold back the others.
     */
    public boolean receiverIsStruggling() {
        return statusCode == null || statusCode >= 500 || statusCode == TOO_MANY_REQUESTS;
    }
}
