package io.github.svikhyatha.redtrace.github;

import java.util.List;

/** Finished GitHub jobs, passed and failed (D-074). */
interface JobRunStore {
    /** Most rows GET /job-runs returns. */
    int MAX_LIST = 100;

    /** Records a finished job once. False if the job was recorded already. */
    boolean record(FinishedJob job);

    /** True if the job is recorded as failed and its failed tests have not been read yet. */
    boolean needsFailedTests(long jobId);

    /** Stores the failed tests read from a failed job's log. */
    void setFailedTests(long jobId, List<String> tests);

    /** The recorded job, if any. */
    java.util.Optional<JobRun> find(long jobId);

    /** The failed tests stored for a job: empty if none or not read yet. */
    List<String> failedTests(long jobId);

    /** True if an earlier attempt of the same job in the same run failed: only then can a pass make a test flaky. */
    boolean hadFailedAttempt(FinishedJob passed);

    /** Newest first, at most MAX_LIST; only one repository if repo is not null. */
    List<JobRun> recent(String repo);
}
