package io.redtrace.setb;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Redtrace flaky case h1d: fails with chance 0.5 on each attempt. */
class RandomTest {

    @Test
    void coinFlip() {
        double roll = Math.random();
        assertTrue(roll >= 0.5, "coin flip failed: " + roll);
    }
}
