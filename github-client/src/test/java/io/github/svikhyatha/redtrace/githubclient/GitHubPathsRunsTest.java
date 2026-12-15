package io.github.svikhyatha.redtrace.githubclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class GitHubPathsRunsTest {

    @Test
    void buildsRepositoryRunsAndJobsPaths() {
        assertEquals("/repos/octo/demo", GitHubPaths.repository("octo", "demo"));
        assertEquals(
                "/repos/octo/demo/actions/runs?status=failure&per_page=10", GitHubPaths.failedRuns("octo", "demo", 10));
        assertEquals(
                "/repos/octo/demo/actions/runs/55/attempts/2/jobs?per_page=100",
                GitHubPaths.runAttemptJobs("octo", "demo", 55, 2));
        assertEquals("/repos/octo/demo/actions/jobs/9/logs", GitHubPaths.jobLogs("octo", "demo", 9));
    }

    @Test
    void enforcesNumericBounds() {
        assertThrows(IllegalArgumentException.class, () -> GitHubPaths.failedRuns("o", "r", 0));
        assertThrows(IllegalArgumentException.class, () -> GitHubPaths.failedRuns("o", "r", 101));
        assertThrows(IllegalArgumentException.class, () -> GitHubPaths.runAttemptJobs("o", "r", 0, 1));
        assertThrows(IllegalArgumentException.class, () -> GitHubPaths.runAttemptJobs("o", "r", 5, 0));
    }

    @Test
    void rejectsBadNamesWithoutEchoingThem() {
        for (String bad : new String[] {"..", "a/b", "x?y", ""}) {
            assertThrows(IllegalArgumentException.class, () -> GitHubPaths.repository(bad, "r"));
            assertThrows(IllegalArgumentException.class, () -> GitHubPaths.failedRuns("o", bad, 5));
            assertThrows(IllegalArgumentException.class, () -> GitHubPaths.runAttemptJobs(bad, "r", 1, 1));
        }
        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> GitHubPaths.repository("evil/../x", "r"));
        assertFalse(error.getMessage().contains("evil"));
    }
}