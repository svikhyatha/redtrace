package io.github.svikhyatha.redtrace.flaky;

/** Works out flaky tests and consistent failures from job_runs when asked; nothing is stored as a flag (D-074). */
public interface FlakyStore {
    /** Most rows of each list. */
    int MAX_LIST = 100;

    /** Flaky tests (most re-run passes first) and consistent failures; only one repository if repo is not null. */
    FlakyReport report(String repo);
}
