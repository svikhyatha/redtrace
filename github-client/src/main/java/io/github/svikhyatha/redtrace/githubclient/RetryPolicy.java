package io.github.svikhyatha.redtrace.githubclient;

import java.time.Duration;
import java.util.Objects;

/**
 * Limits for {@link RetryingRequester}. maxAttempts counts the first call, so 5 means at most 4 retries.
 */
public record RetryPolicy(
        int maxAttempts,
        Duration baseDelay,
        Duration maxDelay,
        Duration defaultRateLimitWait,
        Duration maxRateLimitWait,
        Duration rateLimitMargin) {

    public RetryPolicy {
        Objects.requireNonNull(baseDelay, "baseDelay");
        Objects.requireNonNull(maxDelay, "maxDelay");
        Objects.requireNonNull(defaultRateLimitWait, "defaultRateLimitWait");
        Objects.requireNonNull(maxRateLimitWait, "maxRateLimitWait");
        Objects.requireNonNull(rateLimitMargin, "rateLimitMargin");
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be at least 1");
        }
        if (baseDelay.isZero() || baseDelay.isNegative()) {
            throw new IllegalArgumentException("baseDelay must be positive");
        }
        if (maxDelay.compareTo(baseDelay) < 0) {
            throw new IllegalArgumentException("maxDelay must not be smaller than baseDelay");
        }
        if (defaultRateLimitWait.isNegative() || maxRateLimitWait.isNegative() || rateLimitMargin.isNegative()) {
            throw new IllegalArgumentException("rate-limit durations must not be negative");
        }
    }

    /** Conservative defaults. The 60 second default wait is an assumption to confirm in the pilot. */
    public static RetryPolicy standard() {
        return new RetryPolicy(
                5,
                Duration.ofMillis(500),
                Duration.ofSeconds(30),
                Duration.ofSeconds(60),
                Duration.ofMinutes(65),
                Duration.ofSeconds(1));
    }

    /** Exponential delay for the n-th failed attempt (1-based), capped, with jitter between 50% and 100%. */
    Duration backoff(int failedAttempts, double random) {
        int shift = Math.min(Math.max(failedAttempts - 1, 0), 20);
        Duration raw = baseDelay.multipliedBy(1L << shift);
        Duration capped = raw.compareTo(maxDelay) > 0 ? maxDelay : raw;
        double factor = 0.5 + 0.5 * Math.min(1.0, Math.max(0.0, random));
        return Duration.ofMillis(Math.round(capped.toMillis() * factor));
    }
}