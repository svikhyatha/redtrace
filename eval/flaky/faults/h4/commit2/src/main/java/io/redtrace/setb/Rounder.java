package io.redtrace.setb;

/** Rounding helper for Redtrace flaky case h4 (commit 2 fixes the bug). */
public final class Rounder {

    private Rounder() {
    }

    public static long roundHalfUp(double value) {
        return Math.round(value);
    }
}
