package io.redtrace.setb;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Redtrace flaky case h4: fails in commit 1, fixed by commit 2. */
class FixedLaterTest {

    @Test
    void roundsHalfUp() {
        assertEquals(3, Rounder.roundHalfUp(2.5));
    }
}
