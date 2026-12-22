package io.github.svikhyatha.redtrace.github;

import java.util.Optional;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/** The parts of a workflow_job webhook that Redtrace needs, for a job that finished with a failure. */
record WorkflowJobEvent(long installationId, String repo, long jobId, long runId, String headSha) {
    // Strict, because repo and headSha are put into GitHub API paths and JSON.
    private static final Pattern REPO = Pattern.compile("[\\w.-]+/[\\w.-]+");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{40}");

    /** Link to the run, in the form POST /analyses accepts, so groups count one run once. */
    String runUrl() {
        return "https://github.com/" + repo + "/actions/runs/" + runId;
    }

    /**
     * Empty unless the event is a completed job with conclusion failure. Throws IllegalArgumentException if such
     * an event lacks a field or has one in an unexpected form.
     */
    static Optional<WorkflowJobEvent> failedJob(JsonNode event) {
        JsonNode job = event.path("workflow_job");
        if (!"completed".equals(text(event, "action")) || !"failure".equals(text(job, "conclusion"))) {
            return Optional.empty();
        }
        String repo = text(event.path("repository"), "full_name");
        String sha = text(job, "head_sha");
        if (repo == null || !REPO.matcher(repo).matches() || repo.contains("..")) {
            throw new IllegalArgumentException("unexpected repository name");
        }
        if (sha == null || !SHA.matcher(sha).matches()) {
            throw new IllegalArgumentException("unexpected head_sha");
        }
        return Optional.of(new WorkflowJobEvent(id(event.path("installation"), "id"), repo, id(job, "id"),
                id(job, "run_id"), sha));
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.path(field);
        return v.isString() ? v.asString() : null;
    }

    private static long id(JsonNode node, String field) {
        JsonNode v = node.path(field);
        if (!v.isIntegralNumber() || v.asLong() <= 0) {
            throw new IllegalArgumentException("missing or bad " + field);
        }
        return v.asLong();
    }
}
