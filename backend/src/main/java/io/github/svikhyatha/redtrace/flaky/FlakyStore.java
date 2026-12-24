package io.github.svikhyatha.redtrace.flaky;

import java.util.Collection;
import java.util.List;

/** Works out flaky tests and consistent failures from job_runs when asked; nothing is stored as a flag (D-074). */
public interface FlakyStore {
    /** Most rows of each list. */
    int MAX_LIST = 100;

    /** Flaky tests (most re-run passes first) and consistent failures; only one repository if repo is not null. */
    FlakyReport report(String repo);

    /** The tests among these that were flaky before in this repository (all runs), most re-run passes first. */
    List<FlakyTest> known(String repo, Collection<String> tests);

    /** The tests that failed in attempts of this job before the passing attempt. */
    RunFlaky forJob(String repo, long runId, String workflowName, String jobName, int passedAttempt);
}
