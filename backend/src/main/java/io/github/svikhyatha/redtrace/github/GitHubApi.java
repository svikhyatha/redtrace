package io.github.svikhyatha.redtrace.github;

/** The three GitHub calls the App makes. An interface so that tests need no network. */
interface GitHubApi {
    /** A token for one installation of the App. Kept in memory only. */
    String installationToken(long installationId);

    /** The plain-text log of one job. */
    String jobLog(String repo, long jobId, String token);

    /** Adds a finished check run with a neutral conclusion to the commit. */
    void createCheckRun(String repo, String headSha, String name, String title, String summary, String token);

    /** The check run of an analysis, named Redtrace. */
    default void createCheckRun(String repo, String headSha, String title, String summary, String token) {
        createCheckRun(repo, headSha, "Redtrace", title, summary, token);
    }
}
