/** The same values that docker-compose.yml gives the server, so the demo behaves like the real thing. */
export const RULES = {
  maxInProgressPerEndpoint: 100,
  requestTimeoutMs: 5_000,
  maxAttempts: 6,
  firstDelayMs: 1_000,
  maxDelayMs: 10_000,
  pauseAfterFailures: 5,
  pauseMs: 3_000,
}

/** Doubles after each attempt, up to a maximum, then loses up to half at random. Matches RetryPolicy.java. */
export function retryDelay(attemptsMade: number, random: number): number {
  const doubled = RULES.firstDelayMs * 2 ** (attemptsMade - 1)
  return Math.round(Math.min(doubled, RULES.maxDelayMs) * (0.5 + random / 2))
}

/** Most 4xx replies mean the app is running but didn't like this one message. Matches SendResult.java. */
export function receiverIsStruggling(statusCode: number | null): boolean {
  return statusCode === null || statusCode >= 500 || statusCode === 429
}
