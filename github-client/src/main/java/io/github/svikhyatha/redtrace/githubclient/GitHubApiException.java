package io.github.svikhyatha.redtrace.githubclient;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Failure of a GitHub API call. Messages contain only the status, scheme, host and path:
 * never headers, tokens, query strings or response bodies.
 */
public abstract sealed class GitHubApiException extends RuntimeException
        permits GitHubApiException.NotFound,
                GitHubApiException.RateLimited,
                GitHubApiException.Transient,
                GitHubApiException.Client {

    private final int status;

    private GitHubApiException(String message, int status) {
        super(message);
        this.status = status;
    }

    /** HTTP status, or 0 when no response was received. */
    public int status() {
        return status;
    }

    /** HTTP 404 or 410. Not retried: record it (for example a log that has expired). */
    public static final class NotFound extends GitHubApiException {
        NotFound(String message, int status) {
            super(message, status);
        }
    }

    /** HTTP 429, or 403 caused by an exhausted quota or a secondary rate limit. Wait, then retry. */
    public static final class RateLimited extends GitHubApiException {
        private final Instant resetAt;
        private final Duration retryAfter;

        RateLimited(String message, int status, Instant resetAt, Duration retryAfter) {
            super(message, status);
            this.resetAt = resetAt;
            this.retryAfter = retryAfter;
        }

        public Optional<Instant> resetAt() {
            return Optional.ofNullable(resetAt);
        }

        public Optional<Duration> retryAfter() {
            return Optional.ofNullable(retryAfter);
        }
    }

    /** HTTP 5xx or an I/O failure (timeout, connection refused). Safe to retry with backoff. */
    public static final class Transient extends GitHubApiException {
        Transient(String message, int status) {
            super(message, status);
        }
    }

    /** Any other 4xx. A retry will not help. */
    public static final class Client extends GitHubApiException {
        Client(String message, int status) {
            super(message, status);
        }
    }
}