package io.github.svikhyatha.redtrace.github;

import java.time.Instant;
import java.util.List;

/** One row of job_runs, as GET /job-runs returns it. failedTests is null while a failed job's log is unread. */
public record JobRun(long jobId, String repo, long runId, int runAttempt, String workflowName, String jobName,
                     String headSha, String conclusion, List<String> failedTests, Instant createdAt) {
}
