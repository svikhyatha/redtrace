package io.github.svikhyatha.redtrace.githubclient;

import java.util.regex.Pattern;

/** Builds API paths from validated parts, so a repository name can never change the shape of the path. */
public final class GitHubPaths {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_.-]{1,100}");

    private GitHubPaths() {
    }

    public static String jobLogs(String owner, String repo, long jobId) {
        if (jobId <= 0) {
            throw new IllegalArgumentException("jobId must be positive");
        }
        return "/repos/" + name(owner, "owner") + "/" + name(repo, "repo") + "/actions/jobs/" + jobId + "/logs";
    }

    private static String name(String value, String what) {
        if (value == null || !NAME.matcher(value).matches() || value.chars().allMatch(c -> c == '.')) {
            throw new IllegalArgumentException("Invalid " + what + " name");
        }
        return value;
    }
}