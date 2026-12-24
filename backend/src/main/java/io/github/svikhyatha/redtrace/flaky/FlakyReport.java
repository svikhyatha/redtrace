package io.github.svikhyatha.redtrace.flaky;

import java.util.List;

/** What GET /flaky returns: flaky tests and, separately, consistent failures. */
public record FlakyReport(List<FlakyTest> flaky, List<ConsistentFailure> consistent) {
}
