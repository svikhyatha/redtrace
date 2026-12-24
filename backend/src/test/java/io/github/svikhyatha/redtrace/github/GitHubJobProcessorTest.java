package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyses.AnalysisResponse;
import io.github.svikhyatha.redtrace.analyses.AnalysisService;
import io.github.svikhyatha.redtrace.analyses.FakeAnalysisStore;
import java.util.List;
import org.junit.jupiter.api.Test;

class GitHubJobProcessorTest {
    static final String SHA = "0123456789abcdef0123456789abcdef01234567";
    static final WorkflowJobEvent JOB = new WorkflowJobEvent(77, "octo-org/example", 9001, 5005, SHA);

    private final FakeAnalysisStore store = new FakeAnalysisStore();
    private final FakeGitHub github = new FakeGitHub();
    private final FakeJobRunStore runs = new FakeJobRunStore();
    private final FakeFlakyStore flaky = new FakeFlakyStore();
    private final GitHubJobProcessor processor =
            new GitHubJobProcessor(github, new AnalysisService(store), store, runs, flaky);
    private static final WorkflowJobEvent PASSED =
            new WorkflowJobEvent(77, "octo-org/example", 9100, 5005, SHA, WorkflowJobEvent.FLAKY);

    private void recordPassed() {
        runs.record(new FinishedJob(77, "octo-org/example", 9100, 5005, 2, "ci", "build", SHA, false));
    }

    @Test
    void aPassedReRunPostsItsFlakyTests() {
        recordPassed();
        flaky.forJob = new io.github.svikhyatha.redtrace.flaky.RunFlaky(false, java.util.Map.of("a.b.CalcTest.adds", 2));
        processor.process(PASSED);
        assertEquals("ci build 2", flaky.askedJob);
        assertEquals(List.of("token 77", "check octo-org/example " + SHA + " ghs_fake"), github.calls);
        assertEquals(CheckRunText.FLAKY_NAME, github.checkName);
        assertEquals("Flaky test: CalcTest.adds", github.checkTitle);
        assertTrue(github.checkSummary.contains("`a.b.CalcTest.adds` failed 2 times, passed on re-run"));
        assertTrue(store.saved.isEmpty());
    }

    @Test
    void aPassedReRunAfterNonTestFailuresPostsNothing() {
        recordPassed();
        flaky.forJob = new io.github.svikhyatha.redtrace.flaky.RunFlaky(false, java.util.Map.of());
        processor.process(PASSED);
        assertTrue(github.calls.isEmpty());
    }

    @Test
    void aPassedReRunWaitsWhileAnEarlierLogIsUnread() {
        recordPassed();
        flaky.forJob = new io.github.svikhyatha.redtrace.flaky.RunFlaky(true, java.util.Map.of("a.b.X.y", 1));
        assertThrows(IllegalStateException.class, () -> processor.process(PASSED));
        assertTrue(github.calls.isEmpty());
    }

    @Test
    void aFailureOnAKnownFlakyTestSaysSoFirst() {
        recordFailed(9001);
        github.log = "[ERROR] a.b.CalcTest.adds -- Time elapsed: 0.01 s <<< FAILURE!\n";
        flaky.known = List.of(new io.github.svikhyatha.redtrace.flaky.FlakyTest("octo-org/example", "a.b.CalcTest.adds",
                3, 2, java.time.Instant.EPOCH, "https://github.com/octo-org/example/actions/runs/1"));
        processor.process(JOB);
        assertEquals(List.of("a.b.CalcTest.adds"), flaky.askedTests);
        assertEquals("Redtrace", github.checkName);
        assertTrue(github.checkSummary.startsWith("**" + CheckRunText.KNOWN_FLAKY + "**"), github.checkSummary);
        assertTrue(github.checkSummary.contains("`a.b.CalcTest.adds`: failed 3 times, passed on re-run (2 runs)"));
    }

    @Test
    void aFailureWithoutKnownFlakyTestsHasNoNote() {
        recordFailed(9001);
        processor.process(JOB);
        assertTrue(!github.checkSummary.contains(CheckRunText.KNOWN_FLAKY));
    }

    private void recordFailed(long jobId) {
        runs.record(new FinishedJob(77, "octo-org/example", jobId, 5005, 1, "ci", "build", SHA, true));
    }

    @Test
    void theFailedTestsAreReadFromTheWholeLog() {
        recordFailed(9001);
        github.log = "[ERROR] a.b.CalcTest.adds -- Time elapsed: 0.01 s <<< FAILURE!\n" + "x\n".repeat(600_000)
                + "[ERROR] a.b.CalcTest.adds -- Time elapsed: 0.01 s <<< FAILURE!\n"
                + "[ERROR] a.b.SlowTest.answers -- Time elapsed: 1.2 s <<< ERROR!\n";
        processor.process(JOB);
        assertEquals(List.of("a.b.CalcTest.adds", "a.b.SlowTest.answers"), runs.tests.get(9001L));
        assertEquals(1, store.saved.size());
    }

    @Test
    void aNetworkFailureHasNoFailedTests() {
        recordFailed(9001);
        processor.process(JOB);
        assertEquals(List.of(), runs.tests.get(9001L));
    }

    @Test
    void whenOnlyTheTestsAreMissingTheLogIsReadAgainButNotStoredTwice() {
        processor.process(JOB);
        recordFailed(9001);
        github.calls.clear();
        processor.process(JOB);
        assertEquals(List.of("token 77", "log octo-org/example 9001 ghs_fake", "check octo-org/example " + SHA + " ghs_fake"),
                github.calls);
        assertEquals(List.of(), runs.tests.get(9001L));
        assertEquals(1, store.saved.size());
    }

    @Test
    void aFailedJobIsDownloadedAnalyzedStoredAndAnswered() {
        processor.process(JOB);
        assertEquals(List.of("token 77", "log octo-org/example 9001 ghs_fake", "check octo-org/example " + SHA + " ghs_fake"),
                github.calls);
        AnalysisResponse a = store.saved.getFirst();
        assertEquals("INFRA_NETWORK", a.failureClass());
        assertEquals("https://github.com/octo-org/example/actions/runs/5005", a.runUrl());
        assertEquals("octo-org/example", store.gitHubJobs.get(9001L));
        assertEquals("INFRA_NETWORK", github.checkTitle);
        assertTrue(github.checkSummary.contains("curl: (6) Could not resolve host: repo.example.invalid"));
    }

    @Test
    void aRetryAfterTheCheckRunFailedReusesTheStoredAnalysis() {
        recordFailed(9001);
        github.failOnCheck = new GitHubException("check run: GitHub answered 502");
        assertThrows(GitHubException.class, () -> processor.process(JOB));
        assertEquals(1, store.saved.size());

        github.failOnCheck = null;
        github.calls.clear();
        processor.process(JOB);
        assertEquals(List.of("token 77", "check octo-org/example " + SHA + " ghs_fake"), github.calls);
        assertEquals(1, store.saved.size());
    }

    @Test
    void aSecondJobOfTheSameRunIsStoredWithTheSameRunLink() {
        processor.process(JOB);
        processor.process(new WorkflowJobEvent(77, "octo-org/example", 9002, 5005, SHA));
        assertEquals(2, store.saved.size());
        assertEquals(store.saved.get(0).runUrl(), store.saved.get(1).runUrl());
    }

    @Test
    void aVeryLongLogKeepsItsEnd() {
        github.log = "x\n".repeat(600_000) + TestFiles.LOG;
        processor.process(JOB);
        assertEquals("INFRA_NETWORK", store.saved.getFirst().failureClass());
    }

    @Test
    void whenTheDownloadFailsNothingIsStoredOrPosted() {
        github.failOnLog = new GitHubException("job log: GitHub answered 404");
        assertThrows(GitHubException.class, () -> processor.process(JOB));
        assertTrue(store.saved.isEmpty());
        assertTrue(github.calls.stream().noneMatch(c -> c.startsWith("check")));
    }
}
