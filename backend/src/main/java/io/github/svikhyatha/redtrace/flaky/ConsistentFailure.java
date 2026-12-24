package io.github.svikhyatha.redtrace.flaky;

import java.time.Instant;

/** A test that failed in every attempt of a job in a run with 2 or more attempts, and the job never passed. */
public record ConsistentFailure(String repo, String test, int runs, int failedAttempts, Instant lastSeen,
                                String lastRunUrl) {
}
