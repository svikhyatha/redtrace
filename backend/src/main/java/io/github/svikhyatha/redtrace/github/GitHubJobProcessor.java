package io.github.svikhyatha.redtrace.github;

import io.github.svikhyatha.redtrace.analyses.AnalysisResponse;
import io.github.svikhyatha.redtrace.analyses.AnalysisService;
import io.github.svikhyatha.redtrace.analyses.AnalysisStore;
import org.springframework.stereotype.Service;

/**
 * Does the work for one failed job: download its log, analyze and store it, post a check run.
 * Safe to run again after a failure: an analysis stored earlier is reused, so the log is downloaded and stored
 * once, and the check run is posted again only if the earlier try did not finish.
 */
@Service
class GitHubJobProcessor {
    private final GitHubApi github;
    private final AnalysisService analyses;
    private final AnalysisStore store;

    GitHubJobProcessor(GitHubApi github, AnalysisService analyses, AnalysisStore store) {
        this.github = github;
        this.analyses = analyses;
        this.store = store;
    }

    void process(WorkflowJobEvent e) {
        String token = github.installationToken(e.installationId());
        AnalysisResponse analysis = store.findGitHubJob(e.jobId()).orElseGet(() -> {
            String log = github.jobLog(e.repo(), e.jobId(), token);
            return analyses.analyzeGitHubJob(log, e.runUrl(), e.repo(), e.jobId())
                    .or(() -> store.findGitHubJob(e.jobId()))
                    .orElseThrow(() -> new IllegalStateException("analysis of job " + e.jobId() + " not found"));
        });
        github.createCheckRun(e.repo(), e.headSha(), CheckRunText.title(analysis), CheckRunText.summary(analysis),
                token);
    }
}
