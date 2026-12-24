package io.github.svikhyatha.redtrace.flaky;

import java.util.Map;

/**
 * The tests that failed in the earlier attempts of one job before a passing attempt, with how many of those attempts
 * each failed in. pending is true while a failed attempt's tests have not been read yet.
 */
public record RunFlaky(boolean pending, Map<String, Integer> failedThenPassed) {
}
