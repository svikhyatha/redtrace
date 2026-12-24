package io.github.svikhyatha.redtrace.github;

import io.github.svikhyatha.redtrace.analyses.AnalysisResponse;
import io.github.svikhyatha.redtrace.analyses.AnalysisService;
import io.github.svikhyatha.redtrace.analyses.AnalysisStore;
import io.github.svikhyatha.redtrace.analyzer.tests.FailedTests;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Does the work for one failed job: download its log, read its failed tests (D-074), analyze and store it, post a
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

    GitHubJobProcessor(GitHubApi github, AnalysisService analyses, AnalysisStore store, JobRunStore runs) {
        this.github = github;
        this.analyses = analyses;
        this.store = store;
        this.runs = runs;
    }

    void process(WorkflowJobEvent e) {
        String token = github.installationToken(e.installationId());
        Optional<AnalysisResponse> stored = store.findGitHubJob(e.jobId());
        boolean needsTests = runs.needsFailedTests(e.jobId());
        String log = stored.isEmpty() || needsTests ? github.jobLog(e.repo(), e.jobId(), token) : null;
        if (needsTests) {
            // Read from the whole log, before AnalysisService cuts a long one to its end.
            runs.setFailedTests(e.jobId(), FailedTests.from(log));
        }
        AnalysisResponse analysis = stored.orElseGet(() -> analyses.analyzeGitHubJob(log, e.runUrl(), e.repo(), e.jobId())
                .or(() -> store.findGitHubJob(e.jobId()))
                .orElseThrow(() -> new IllegalStateException("analysis of job " + e.jobId() + " not found")));
        github.createCheckRun(e.repo(), e.headSha(), CheckRunText.title(analysis), CheckRunText.summary(analysis),
                token);
    }
}
