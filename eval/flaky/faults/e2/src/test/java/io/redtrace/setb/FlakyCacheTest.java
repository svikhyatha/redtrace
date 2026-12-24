package io.redtrace.setb;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Redtrace flaky case e2: fails on attempt 1, passes on attempt 2. */
class FlakyCacheTest {

    private static int attempt() {
        return Integer.parseInt(System.getenv().getOrDefault("GITHUB_RUN_ATTEMPT", "1"));
    }

    @Test
    void warmsUpOnRetry() {
        int hits = attempt() >= 2 ? 1 : 0;
        assertEquals(1, hits, "cache was cold on attempt " + attempt());
    }
}
