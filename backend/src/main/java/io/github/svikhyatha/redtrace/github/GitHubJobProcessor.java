package io.github.svikhyatha.redtrace.github;

import io.github.svikhyatha.redtrace.analyses.AnalysisResponse;
import io.github.svikhyatha.redtrace.analyses.AnalysisService;
import io.github.svikhyatha.redtrace.analyses.AnalysisStore;
import io.github.svikhyatha.redtrace.analyzer.tests.FailedTests;
import io.github.svikhyatha.redtrace.flaky.FlakyStore;
import io.github.svikhyatha.redtrace.flaky.RunFlaky;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Does the work for one queued job. A passed re-run (kind FLAKY) gets a check run naming its flaky tests, if any.
 * A failed job: download its log, read its failed tests (D-074), analyze and store it, post a
 * check run. Safe to run again after a failure: an analysis and failed tests stored earlier are reused, so the log
 * is downloaded again only if one of them is missing, and the check run is posted again only if the earlier try
 * did not finish.
 */
@Service
class GitHubJobProcessor {
    private final GitHubApi github;
    private final AnalysisService analyses;
    private final AnalysisStore store;
    private final JobRunStore runs;
    private final FlakyStore flaky;

    GitHubJobProcessor(GitHubApi github, AnalysisService analyses, AnalysisStore store, JobRunStore runs,
                       FlakyStore flaky) {
        this.github = github;
        this.analyses = analyses;
        this.store = store;
        this.runs = runs;
        this.flaky = flaky;
    }

    void process(WorkflowJobEvent e) {
        if (WorkflowJobEvent.FLAKY.equals(e.kind())) {
            checkFlaky(e);
            return;
        }
        String token = github.installationToken(e.installationId());
        Optional<AnalysisResponse> stored = store.findGitHubJob(e.jobId());
        boolean needsTests = runs.needsFailedTests(e.jobId());
        String log = stored.isEmpty() || needsTests ? github.jobLog(e.repo(), e.jobId(), token) : null;
        List<String> tests;
        if (needsTests) {
            // Read from the whole log, before AnalysisService cuts a long one to its end.
            tests = FailedTests.from(log);
            runs.setFailedTests(e.jobId(), tests);
        } else {
            tests = runs.failedTests(e.jobId());
        }
        AnalysisResponse analysis = stored.orElseGet(() -> analyses.analyzeGitHubJob(log, e.runUrl(), e.repo(), e.jobId())
                .or(() -> store.findGitHubJob(e.jobId()))
                .orElseThrow(() -> new IllegalStateException("analysis of job " + e.jobId() + " not found")));
        github.createCheckRun(e.repo(), e.headSha(), CheckRunText.title(analysis),
                CheckRunText.summary(analysis, flaky.known(e.repo(), tests)), token);
    }

    /** A passed re-run: post which tests failed before and passed now. Nothing to post after non-test failures. */
    private void checkFlaky(WorkflowJobEvent e) {
        JobRun passed = runs.find(e.jobId())
                .orElseThrow(() -> new IllegalStateException("job " + e.jobId() + " not recorded"));
        RunFlaky found = flaky.forJob(passed.repo(), passed.runId(), passed.workflowName(), passed.jobName(),
                passed.runAttempt());
        if (found.pending()) {
            // An earlier failed attempt is still waiting for its log to be read; the queue tries again later.
            throw new IllegalStateException("earlier attempts of job " + e.jobId() + " not read yet");
        }
        if (found.failedThenPassed().isEmpty()) {
            return;
        }
        String token = github.installationToken(e.installationId());
        github.createCheckRun(e.repo(), e.headSha(), CheckRunText.FLAKY_NAME,
                CheckRunText.flakyTitle(found.failedThenPassed()), CheckRunText.flakySummary(found.failedThenPassed()),
                token);
    }
}
