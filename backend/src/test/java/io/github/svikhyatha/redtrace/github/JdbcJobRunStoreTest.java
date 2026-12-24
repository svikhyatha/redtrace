package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** Runs the job_runs SQL against PostgreSQL, like JdbcJobQueueTest. Rows are rolled back. */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "REDTRACE_DB_TEST", matches = "true")
class JdbcJobRunStoreTest {
    @Autowired
    private JobRunStore runs;

    private static long newId() {
        return Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000_000L) + 1;
    }

    private static String repo() {
        return "test-org/r" + newId();
    }

    @Test
    void aFailedJobIsRecordedOnceAndGetsItsTestsLater() {
        String repo = repo();
        long id = newId();
        FinishedJob job = new FinishedJob(77, repo, id, 5005, 1, "ci", "build", GitHubJobProcessorTest.SHA, true);
        assertTrue(runs.record(job));
        assertFalse(runs.record(job));
        assertTrue(runs.needsFailedTests(id));
        JobRun before = runs.recent(repo).getFirst();
        assertNull(before.failedTests());
        assertEquals("failure", before.conclusion());

        runs.setFailedTests(id, List.of("a.b.CalcTest.adds", "a.b.ShapeTest.readsDigits(String)[3]"));
        assertFalse(runs.needsFailedTests(id));
        assertEquals(List.of("a.b.CalcTest.adds", "a.b.ShapeTest.readsDigits(String)[3]"),
                runs.recent(repo).getFirst().failedTests());
    }

    @Test
    void aPassedJobHasNoFailedTestsAndNewestComesFirst() {
        String repo = repo();
        long failed = newId();
        long passed = newId();
        runs.record(new FinishedJob(77, repo, failed, 5005, 1, "ci", "build", GitHubJobProcessorTest.SHA, true));
        runs.record(new FinishedJob(77, repo, passed, 5005, 2, "ci", "build", GitHubJobProcessorTest.SHA, false));
        assertFalse(runs.needsFailedTests(passed));
        List<JobRun> list = runs.recent(repo);
        assertEquals(2, list.size());
        assertEquals(passed, list.get(0).jobId());
        assertEquals(2, list.get(0).runAttempt());
        assertEquals(List.of(), list.get(0).failedTests());
        assertEquals("success", list.get(0).conclusion());
        assertFalse(runs.recent(null).isEmpty());
    }

    @Test
    void anUnknownJobNeedsNothing() {
        assertFalse(runs.needsFailedTests(newId()));
    }

    @Test
    void findFailedTestsAndEarlierFailedAttempts() {
        String repo = repo();
        long failed = newId();
        long passed = newId();
        FinishedJob pass2 = new FinishedJob(77, repo, passed, 5005, 2, "ci", "build", GitHubJobProcessorTest.SHA, false);
        assertFalse(runs.hadFailedAttempt(pass2));
        runs.record(new FinishedJob(77, repo, failed, 5005, 1, "ci", "build", GitHubJobProcessorTest.SHA, true));
        assertEquals(List.of(), runs.failedTests(failed));
        runs.setFailedTests(failed, List.of("a.b.T.x"));
        assertEquals(List.of("a.b.T.x"), runs.failedTests(failed));
        assertTrue(runs.hadFailedAttempt(pass2));
        assertFalse(runs.hadFailedAttempt(new FinishedJob(77, repo, passed, 5005, 2, "ci", "lint",
                GitHubJobProcessorTest.SHA, false)));
        assertFalse(runs.hadFailedAttempt(new FinishedJob(77, repo, passed, 5006, 2, "ci", "build",
                GitHubJobProcessorTest.SHA, false)));
        runs.record(pass2);
        assertEquals(2, runs.find(passed).orElseThrow().runAttempt());
        assertTrue(runs.find(newId()).isEmpty());
    }
}
