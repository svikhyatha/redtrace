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
    private final GitHubJobProcessor processor = new GitHubJobProcessor(github, new AnalysisService(store), store);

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
