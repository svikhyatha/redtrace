package io.github.svikhyatha.redtrace.ratelimit;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

/**
 * Counts requests in fixed one-minute windows: at most perClient per client address and at most total for all.
 * All counts are dropped when a new minute starts, and at most MAX_CLIENTS addresses are tracked, so memory
 * stays small even under many addresses; past that, unknown addresses share one count.
 */
final class RateLimiter {
    static final int MAX_CLIENTS = 10_000;
    private static final String OTHERS = "*others*";

    private final int perClient;
    private final int total;
    private final Clock clock;
    private final Map<String, Integer> counts = new HashMap<>();
    private long minute = -1;
    private int all;

    RateLimiter(int perClient, int total, Clock clock) {
        this.perClient = perClient;
        this.total = total;
        this.clock = clock;
    }

    /** True if the request may go on; it is then counted. A refused request is not counted. */
    synchronized boolean allow(String client) {
        long now = clock.millis() / 60_000;
        if (now != minute) {
            minute = now;
            counts.clear();
            all = 0;
        }
        String key = counts.containsKey(client) || counts.size() < MAX_CLIENTS ? client : OTHERS;
        int used = counts.getOrDefault(key, 0);
        if (all >= total || used >= perClient) {
            return false;
        }
        counts.put(key, used + 1);
        all++;
        return true;
    }

    /** Seconds until the current window ends, at least 1. */
    long secondsLeft() {
        return Math.max(1, 60 - (clock.millis() / 1000) % 60);
    }
}
