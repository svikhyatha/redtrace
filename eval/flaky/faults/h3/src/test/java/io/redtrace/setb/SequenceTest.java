package io.redtrace.setb;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Redtrace flaky case h3: one test fails on attempt 1, another on attempt 2, attempt 3 passes. */
class SequenceTest {

    private static int attempt() {
        return Integer.parseInt(System.getenv().getOrDefault("GITHUB_RUN_ATTEMPT", "1"));
    }

    @Test
    void failsOnAttemptOne() {
        assertTrue(attempt() != 1, "simulated failure on attempt 1");
    }

    @Test
    void failsOnAttemptTwo() {
        assertTrue(attempt() != 2, "simulated failure on attempt 2");
    }
}
