package io.github.svikhyatha.redtrace.flaky;

import java.time.Instant;

/**
 * A test that failed and then passed on a re-run of the same job in the same run (D-074). failedThenPassed counts
 * only failed attempts that a later passing attempt followed; runs is the number of runs where that happened.
 */
public record FlakyTest(String repo, String test, int failedThenPassed, int runs, Instant lastSeen, String lastRunUrl) {
}
