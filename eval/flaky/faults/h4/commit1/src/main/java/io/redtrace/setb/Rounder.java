package io.redtrace.setb;

/** Rounding helper for Redtrace flaky case h4 (commit 1 has a bug). */
public final class Rounder {

    private Rounder() {
    }

    public static long roundHalfUp(double value) {
        return (long) value;
    }
}
