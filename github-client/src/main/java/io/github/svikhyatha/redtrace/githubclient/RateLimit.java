package io.github.svikhyatha.redtrace.githubclient;

import java.net.http.HttpHeaders;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Primary rate-limit information from the x-ratelimit-* response headers.
 */
public record RateLimit(int limit, int remaining, int used, Instant resetAt, String resource) {

    public RateLimit {
        Objects.requireNonNull(resetAt, "resetAt");
        Objects.requireNonNull(resource, "resource");
    }

    /** Returns empty when the headers are missing or malformed; never throws. */
    static Optional<RateLimit> parse(HttpHeaders headers) {
        OptionalLong limit = number(headers, "x-ratelimit-limit");
        OptionalLong remaining = number(headers, "x-ratelimit-remaining");
        OptionalLong reset = number(headers, "x-ratelimit-reset");
        if (limit.isEmpty() || remaining.isEmpty() || reset.isEmpty()) {
            return Optional.empty();
        }
        long used = number(headers, "x-ratelimit-used").orElse(limit.getAsLong() - remaining.getAsLong());
        String resource = headers.firstValue("x-ratelimit-resource").orElse("unknown");
        try {
            return Optional.of(new RateLimit(
                    toInt(limit.getAsLong()),
                    toInt(remaining.getAsLong()),
                    toInt(used),
                    Instant.ofEpochSecond(reset.getAsLong()),
                    resource));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }

    private static OptionalLong number(HttpHeaders headers, String name) {
        Optional<String> value = headers.firstValue(name);
        if (value.isEmpty()) {
            return OptionalLong.empty();
        }
        try {
            return OptionalLong.of(Long.parseLong(value.get().trim()));
        } catch (NumberFormatException e) {
            return OptionalLong.empty();
        }
    }

    private static int toInt(long value) {
        return (int) Math.max(0, Math.min(value, Integer.MAX_VALUE));
    }
}