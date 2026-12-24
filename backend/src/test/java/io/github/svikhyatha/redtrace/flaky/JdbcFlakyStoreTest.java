package io.github.svikhyatha.redtrace.flaky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** The flaky rule of D-074 against PostgreSQL, one made-up repository per scenario. Rows are rolled back. */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "REDTRACE_DB_TEST", matches = "true")
class JdbcFlakyStoreTest {
    private static final String SHA = "0123456789abcdef0123456789abcdef01234567";
    private static final AtomicLong JOB_IDS = new AtomicLong(
            Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000_000L) + 1);

    @Autowired
    private FlakyStore store;
    @Autowired
    private JdbcClient jdbc;
    private final String repo = "test-org/f" + JOB_IDS.get();

    /** One attempt of job "build" in workflow "ci". tests null = log not read; passed = the attempt passed. */
    private void attempt(long run, int attempt, String job, boolean passed, String... tests) {
        jdbc.sql("""
                        INSERT INTO job_runs (job_id, repo, run_id, run_attempt, workflow_name, job_name, head_sha,
                                              conclusion, failed_tests)
                        VALUES (?, ?, ?, ?, 'ci', ?, ?, ?, ?)
                        """)
                .params(JOB_IDS.incrementAndGet(), repo, run, attempt, job, SHA, passed ? "success" : "failure",
                        passed ? new String[0] : tests)
                .update();
    }

    private void fail(long run, int attempt, String... tests) {
        attempt(run, attempt, "build", false, tests);
    }

    private void pass(long run, int attempt) {
        attempt(run, attempt, "build", true);
    }

    private FlakyReport report() {
        return store.report(repo);
    }

    private List<String> flakyLines() {
        return report().flaky().stream().map(f -> f.test() + " n=" + f.failedThenPassed() + " runs=" + f.runs()).toList();
    }

    private List<String> consistentLines() {
        return report().consistent().stream()
                .map(c -> c.test() + " runs=" + c.runs() + " failed=" + c.failedAttempts()).toList();
    }

    @Test
    void failThenPassIsFlakyAndRunsAddUp() {
        fail(1, 1, "a.A.t");
        pass(1, 2);
        fail(2, 1, "a.A.t");
        fail(2, 2, "a.A.t");
        pass(2, 3);
        assertEquals(List.of("a.A.t n=3 runs=2"), flakyLines());
        assertEquals(List.of(), consistentLines());
        FlakyTest f = report().flaky().getFirst();
        assertEquals("https://github.com/" + repo + "/actions/runs/2", f.lastRunUrl());
    }

    @Test
    void testAThenTestBThenPassMakesBothFlaky() {
        fail(1, 1, "a.Seq.one");
        fail(1, 2, "a.Seq.two");
        pass(1, 3);
        assertEquals(List.of("a.Seq.one n=1 runs=1", "a.Seq.two n=1 runs=1"), flakyLines().stream().sorted().toList());
    }

    @Test
    void alwaysFailingIsConsistentAndItsNeighbourIsNeither() {
        fail(1, 1, "a.Mixed.flaky", "a.Mixed.always");
        fail(1, 2, "a.Mixed.always");
        fail(1, 3, "a.Mixed.always");
        assertEquals(List.of(), flakyLines());
        assertEquals(List.of("a.Mixed.always runs=1 failed=3"), consistentLines());
    }

    @Test
    void aSingleFailedAttemptIsNeitherFlakyNorConsistent() {
        fail(1, 1, "a.Once.t");
        assertEquals(List.of(), flakyLines());
        assertEquals(List.of(), consistentLines());
    }

    @Test
    void aFixByANewRunIsNotFlaky() {
        fail(1, 1, "a.Fixed.t");
        pass(2, 1);
        assertEquals(List.of(), flakyLines());
    }

    @Test
    void aNonTestFailureOrAnUnreadLogIsNeverFlaky() {
        fail(1, 1);
        pass(1, 2);
        fail(2, 1, (String[]) null);
        pass(2, 2);
        assertEquals(List.of(), flakyLines());
        assertEquals(List.of(), consistentLines());
    }

    @Test
    void aPassOfAnotherJobOrAFailureAfterTheLastPassDoesNotCount() {
        attempt(1, 1, "build", false, "a.Other.t");
        attempt(1, 2, "lint", true);
        fail(2, 1, "a.Late.t");
        pass(2, 2);
        fail(2, 3, "a.Late.t");
        assertEquals(List.of("a.Late.t n=1 runs=1"), flakyLines());
    }

    @Test
    void otherRepositoriesAreLeftOut() {
        fail(1, 1, "a.Mine.t");
        pass(1, 2);
        assertTrue(store.report("test-org/nobody-here").flaky().isEmpty());
        assertEquals(1, report().flaky().size());
    }

    @Test
    void knownFindsOnlyTheNamedTestsThatWereFlaky() {
        fail(1, 1, "a.K.flaky", "a.K.other");
        pass(1, 2);
        fail(2, 1, "a.K.never");
        assertEquals(List.of("a.K.flaky"),
                store.known(repo, List.of("a.K.flaky", "a.K.never")).stream().map(FlakyTest::test).toList());
        assertEquals(List.of(), store.known(repo, List.of()));
        assertEquals(List.of(), store.known("test-org/nobody-here", List.of("a.K.flaky")));
    }

    @Test
    void forJobCountsTheEarlierFailedAttemptsAndSeesUnreadOnes() {
        fail(1, 1, "a.J.one", "a.J.two");
        fail(1, 2, "a.J.two");
        pass(1, 3);
        RunFlaky r = store.forJob(repo, 1, "ci", "build", 3);
        assertEquals(false, r.pending());
        assertEquals(java.util.Map.of("a.J.one", 1, "a.J.two", 2), r.failedThenPassed());
        assertEquals(java.util.Map.of("a.J.one", 1, "a.J.two", 1), store.forJob(repo, 1, "ci", "build", 2).failedThenPassed());

        fail(2, 1, (String[]) null);
        pass(2, 2);
        assertEquals(true, store.forJob(repo, 2, "ci", "build", 2).pending());
        assertTrue(store.forJob(repo, 1, "ci", "lint", 3).failedThenPassed().isEmpty());
    }
}
