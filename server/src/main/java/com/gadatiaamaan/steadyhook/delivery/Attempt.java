package com.gadatiaamaan.steadyhook.delivery;

import java.time.Instant;

public record Attempt(Integer statusCode, String error, String responseBody, int durationMs, Instant attemptedAt) {
}
