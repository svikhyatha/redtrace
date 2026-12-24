package io.redtrace.setb;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Redtrace flaky case e1: fails on attempt 1, passes on attempt 2. */
class FlakyRetryTest {

    private static int attempt() {
        return Integer.parseInt(System.getenv().getOrDefault("GITHUB_RUN_ATTEMPT", "1"));
    }

    @Test
    void passesOnSecondAttempt() {
        assertTrue(attempt() >= 2, "simulated flaky failure on attempt " + attempt());
    }
}
