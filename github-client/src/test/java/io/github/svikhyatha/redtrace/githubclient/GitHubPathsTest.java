package io.github.svikhyatha.redtrace.githubclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class GitHubPathsTest {

    @Test
    void buildsTheJobLogsPath() {
        assertEquals(
                "/repos/octocat/Hello-World/actions/jobs/42/logs",
                GitHubPaths.jobLogs("octocat", "Hello-World", 42));
    }

    @Test
    void acceptsDotsUnderscoresAndHyphensInsideNames() {
        assertEquals("/repos/a.b/c_d-e/actions/jobs/1/logs", GitHubPaths.jobLogs("a.b", "c_d-e", 1));
    }

    @Test
    void rejectsNamesThatCouldChangeThePath() {
        for (String bad : new String[] {"..", ".", "a/b", "a b", "", "x?y", "x#y", "a\\b", "%2e%2e"}) {
            assertThrows(IllegalArgumentException.class, () -> GitHubPaths.jobLogs(bad, "repo", 1), "owner: " + bad);
            assertThrows(IllegalArgumentException.class, () -> GitHubPaths.jobLogs("owner", bad, 1), "repo: " + bad);
        }
        assertThrows(IllegalArgumentException.class, () -> GitHubPaths.jobLogs(null, "repo", 1));
        assertThrows(IllegalArgumentException.class, () -> GitHubPaths.jobLogs("owner", null, 1));
    }

    @Test
    void rejectsNonPositiveJobIdsAndNeverEchoesTheBadInput() {
        assertThrows(IllegalArgumentException.class, () -> GitHubPaths.jobLogs("o", "r", 0));
        assertThrows(IllegalArgumentException.class, () -> GitHubPaths.jobLogs("o", "r", -5));
        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> GitHubPaths.jobLogs("evil/../x", "r", 1));
        assertFalse(error.getMessage().contains("evil"));
    }
}