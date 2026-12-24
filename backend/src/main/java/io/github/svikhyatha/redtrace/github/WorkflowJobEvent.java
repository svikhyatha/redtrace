package io.github.svikhyatha.redtrace.github;

import java.util.Optional;
import tools.jackson.databind.JsonNode;

/**
 * A queued GitHub job. kind ANALYZE: a failed job whose log is analyzed. kind FLAKY: a passed re-run attempt whose
 * earlier failed attempts are checked for flaky tests (D-074).
 */
record WorkflowJobEvent(long installationId, String repo, long jobId, long runId, String headSha, String kind) {
    static final String ANALYZE = "analyze";
    static final String FLAKY = "flaky";

    WorkflowJobEvent(long installationId, String repo, long jobId, long runId, String headSha) {
        this(installationId, repo, jobId, runId, headSha, ANALYZE);
    }

    /** Link to the run, in the form POST /analyses accepts, so groups count one run once. */
    String runUrl() {
        return "https://github.com/" + repo + "/actions/runs/" + runId;
    }

    /**
     * Empty unless the event is a completed job with conclusion failure. Throws IllegalArgumentException if such
     * an event lacks a field or has one in an unexpected form (checked by FinishedJob).
     */
    static Optional<WorkflowJobEvent> failedJob(JsonNode event) {
        return FinishedJob.from(event).filter(FinishedJob::failed).map(FinishedJob::queued);
    }
}
