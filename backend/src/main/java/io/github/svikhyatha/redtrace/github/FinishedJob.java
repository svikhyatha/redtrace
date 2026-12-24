package io.github.svikhyatha.redtrace.github;

import java.util.Optional;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/** A workflow_job that completed with success or failure: what job_runs records (D-074). */
record FinishedJob(long installationId, String repo, long jobId, long runId, int runAttempt, String workflowName,
                   String jobName, String headSha, boolean failed) {
    /** Longest workflow or job name kept. */
    static final int MAX_NAME = 200;
    // Strict, because repo and headSha are put into GitHub API paths and JSON.
    private static final Pattern REPO = Pattern.compile("[\\w.-]+/[\\w.-]+");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{40}");

    /** The queue entry: analyze a failed job, or check a passed one for flaky tests. */
    WorkflowJobEvent queued() {
        return new WorkflowJobEvent(installationId, repo, jobId, runId, headSha,
                failed ? WorkflowJobEvent.ANALYZE : WorkflowJobEvent.FLAKY);
    }

    /**
     * Empty unless the event is a completed job with conclusion success or failure (cancelled and skipped jobs say
     * nothing about a test). Throws IllegalArgumentException if such an event lacks a field or has a bad one.
     */
    static Optional<FinishedJob> from(JsonNode event) {
        JsonNode job = event.path("workflow_job");
        String conclusion = text(job, "conclusion");
        if (!"completed".equals(text(event, "action"))
                || !("failure".equals(conclusion) || "success".equals(conclusion))) {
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
        long attempt = id(job, "run_attempt");
        if (attempt > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("bad run_attempt");
        }
        return Optional.of(new FinishedJob(id(event.path("installation"), "id"), repo, id(job, "id"),
                id(job, "run_id"), (int) attempt, name(job, "workflow_name"), name(job, "name"), sha,
                "failure".equals(conclusion)));
    }

    private static String name(JsonNode node, String field) {
        String v = text(node, field);
        if (v == null) {
            return "";
        }
        return v.length() > MAX_NAME ? v.substring(0, MAX_NAME) : v;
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
