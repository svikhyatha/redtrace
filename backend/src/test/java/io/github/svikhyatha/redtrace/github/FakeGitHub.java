package io.github.svikhyatha.redtrace.github;

import java.util.ArrayList;
import java.util.List;

/** Records calls and returns a fixed log. */
class FakeGitHub implements GitHubApi {
    final List<String> calls = new ArrayList<>();
    String log = TestFiles.LOG;
    String checkName;
    String checkTitle;
    String checkSummary;
    RuntimeException failOnLog;
    RuntimeException failOnCheck;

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
    public void createCheckRun(String repo, String headSha, String name, String title, String summary, String token) {
        calls.add("check " + repo + " " + headSha + " " + token);
        checkName = name;
        if (failOnCheck != null) {
            throw failOnCheck;
        }
        checkTitle = title;
        checkSummary = summary;
    }
}
