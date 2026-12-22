package io.github.svikhyatha.redtrace.github;

import java.util.ArrayList;
import java.util.List;

/** Records calls and returns a fixed log. */
class FakeGitHub implements GitHubApi {
    final List<String> calls = new ArrayList<>();
    String log = TestFiles.LOG;
    String checkTitle;
    String checkSummary;
    RuntimeException failOnLog;

    @Override
    public String installationToken(long installationId) {
        calls.add("token " + installationId);
        return "ghs_fake";
    }

    @Override
    public String jobLog(String repo, long jobId, String token) {
        calls.add("log " + repo + " " + jobId + " " + token);
        if (failOnLog != null) {
            throw failOnLog;
        }
        return log;
    }

    @Override
    public void createCheckRun(String repo, String headSha, String title, String summary, String token) {
        calls.add("check " + repo + " " + headSha + " " + token);
        checkTitle = title;
        checkSummary = summary;
    }
}
