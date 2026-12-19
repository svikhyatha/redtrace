package io.redtrace.setb;

/** Small arithmetic helpers used by the demo tests. */
public final class Calculator {

    private Calculator() {
    }

    public static int add(int a, int b) {
        return a + b;
    }

    public static int multiply(int a, int b) {
        return a * b;
    }

    public static int clamp(int value, int low, int high) {
        if (low > high) {
            throw new IllegalArgumentException("low must not exceed high");
        }
        int lo = low, hi = high;
        if (value < lo) {
            return lo;
        }
        return Math.min(value, hi);
    }
}
