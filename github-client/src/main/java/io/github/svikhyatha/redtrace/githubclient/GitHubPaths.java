package io.github.svikhyatha.redtrace.githubclient;

import java.util.regex.Pattern;

/** Builds API paths from validated parts, so a repository name can never change the shape of a path. */
public final class GitHubPaths {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.-]{1,100}");

    private GitHubPaths() {
    }

    /** GET /repos/{owner}/{repo}. */
    public static String repository(String owner, String repo) {
        return "/repos/" + name(owner, "owner") + "/" + name(repo, "repo");
    }

    /** Failed workflow runs of a repository, newest first (one page). */
    public static String failedRuns(String owner, String repo, int perPage) {
        if (perPage < 1 || perPage > 100) {
            throw new IllegalArgumentException("perPage must be between 1 and 100");
        }
        return repository(owner, repo) + "/actions/runs?status=failure&per_page=" + perPage;
    }

    /** The jobs of one attempt of a workflow run (first page of up to 100 jobs). */
    public static String runAttemptJobs(String owner, String repo, long runId, int attempt) {
        if (runId <= 0) {
            throw new IllegalArgumentException("runId must be positive");
        }
        if (attempt < 1) {
            throw new IllegalArgumentException("attempt must be at least 1");
        }
        return repository(owner, repo) + "/actions/runs/" + runId + "/attempts/" + attempt + "/jobs?per_page=100";
    }

    public static String jobLogs(String owner, String repo, long jobId) {
        if (jobId <= 0) {
            throw new IllegalArgumentException("jobId must be positive");
        }
        return repository(owner, repo) + "/actions/jobs/" + jobId + "/logs";
    }

    private static String name(String value, String what) {
        if (value == null || !NAME.matcher(value).matches() || value.chars().allMatch(c -> c == '.')) {
            throw new IllegalArgumentException("Invalid " + what + " name");
        }
        return value;
    }
}