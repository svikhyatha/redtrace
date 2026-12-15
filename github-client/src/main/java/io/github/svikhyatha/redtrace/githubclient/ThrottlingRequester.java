package io.github.svikhyatha.redtrace.githubclient;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Waits before a request when the last known quota for its bucket is at or below a reserve, instead of
 * running into the limit. Buckets: paths under /search/ use "search", everything else uses "core"; the
 * bucket of a response comes from its x-ratelimit-resource header, and a mismatch means no throttling
 * (fail open; verify in the pilot). Meant for single-threaded use.
 */
public final class ThrottlingRequester implements GitHubRequester {

    private final GitHubRequester delegate;
    private final int reserve;
    private final Duration margin;
    private final Duration maxWait;
    private final Clock clock;
    private final Sleeper sleeper;
    private final WaitListener listener;
    private final Map<String, RateLimit> latest = new ConcurrentHashMap<>();

    public ThrottlingRequester(GitHubRequester delegate, int reserve, Duration margin, Duration maxWait) {
        this(delegate, reserve, margin, maxWait, Clock.systemUTC(), Sleeper.SYSTEM, WaitListener.NONE);
    }

    public ThrottlingRequester(
            GitHubRequester delegate,
            int reserve,
            Duration margin,
            Duration maxWait,
            Clock clock,
            Sleeper sleeper,
            WaitListener listener) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.margin = Objects.requireNonNull(margin, "margin");
        this.maxWait = Objects.requireNonNull(maxWait, "maxWait");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.sleeper = Objects.requireNonNull(sleeper, "sleeper");
        this.listener = Objects.requireNonNull(listener, "listener");
        if (reserve < 0) {
            throw new IllegalArgumentException("reserve must not be negative");
        }
        if (margin.isNegative() || maxWait.isNegative()) {
            throw new IllegalArgumentException("margin and maxWait must not be negative");
        }
        this.reserve = reserve;
    }

    @Override
    public GitHubResponse get(String pathAndQuery) {
        String bucket = bucketFor(pathAndQuery);
        RateLimit known = latest.get(bucket);
        if (known != null && known.remaining() <= reserve) {
            Instant now = clock.instant();
            if (known.resetAt().isAfter(now)) {
                Duration wait = Duration.between(now, known.resetAt()).plus(margin);
                if (wait.compareTo(maxWait) > 0) {
                    throw new GitHubApiException.RateLimited(
                            "Rate-limit reserve reached for bucket " + bucket + " and the reset is too far away",
                            0,
                            known.resetAt(),
                            null);
                }
                listener.onWait(new WaitEvent(WaitEvent.Reason.THROTTLE, 0, wait, pathAndQuery));
                pause(wait);
            }
            latest.remove(bucket, known);
        }
        GitHubResponse response = delegate.get(pathAndQuery);
        response.rateLimit().ifPresent(limit -> latest.put(limit.resource(), limit));
        return response;
    }

    private static String bucketFor(String pathAndQuery) {
        return pathAndQuery != null && pathAndQuery.startsWith("/search/") ? "search" : "core";
    }

    private void pause(Duration duration) {
        try {
            sleeper.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GitHubApiException.Transient("Interrupted while throttling", 0);
        }
    }
}