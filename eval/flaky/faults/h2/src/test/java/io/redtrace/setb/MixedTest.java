package io.redtrace.setb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Redtrace flaky case h2: one flaky test beside one that always fails, so the job never passes. */
class MixedTest {

    private static int attempt() {
        return Integer.parseInt(System.getenv().getOrDefault("GITHUB_RUN_ATTEMPT", "1"));
    }

    @Test
    void flakyOnFirstAttempt() {
        assertTrue(attempt() >= 2, "simulated flaky failure on attempt " + attempt());
    }

    @Test
    void alwaysFails() {
        assertEquals(2, 1 + 2, "real bug");
    }
}
