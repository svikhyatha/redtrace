package io.redtrace.setb;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Redtrace flaky case h5: a test in a nested class fails on attempt 1 only. */
class NestedTest {

    private static int attempt() {
        return Integer.parseInt(System.getenv().getOrDefault("GITHUB_RUN_ATTEMPT", "1"));
    }

    @Nested
    class WhenEmpty {

        @Test
        void returnsZero() {
            assertEquals(0, attempt() >= 2 ? 0 : 1, "simulated flaky failure on attempt " + attempt());
        }
    }
}
