package io.github.svikhyatha.redtrace.github;

import io.github.svikhyatha.redtrace.flaky.FlakyReport;
import io.github.svikhyatha.redtrace.flaky.FlakyStore;
import io.github.svikhyatha.redtrace.flaky.FlakyTest;
import io.github.svikhyatha.redtrace.flaky.RunFlaky;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Returns what a test sets and records what it was asked. */
class FakeFlakyStore implements FlakyStore {
    List<FlakyTest> known = List.of();
    RunFlaky forJob = new RunFlaky(false, Map.of());
    List<String> askedTests;
    String askedJob;

    @Override
    public FlakyReport report(String repo) {
        return new FlakyReport(known, List.of());
    }

    @Override
    public List<FlakyTest> known(String repo, Collection<String> tests) {
        askedTests = List.copyOf(tests);
        return known.stream().filter(f -> tests.contains(f.test())).toList();
    }

    @Override
    public RunFlaky forJob(String repo, long runId, String workflowName, String jobName, int passedAttempt) {
        askedJob = workflowName + " " + jobName + " " + passedAttempt;
        return forJob;
    }
}
