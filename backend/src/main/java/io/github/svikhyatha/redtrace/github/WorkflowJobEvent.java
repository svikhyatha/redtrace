package io.github.svikhyatha.redtrace.github;

import java.util.Optional;
import tools.jackson.databind.JsonNode;

/** The parts of a workflow_job webhook that the queue needs, for a job that finished with a failure. */
record WorkflowJobEvent(long installationId, String repo, long jobId, long runId, String headSha) {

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
