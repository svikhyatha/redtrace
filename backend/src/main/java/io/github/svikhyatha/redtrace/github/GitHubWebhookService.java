package io.github.svikhyatha.redtrace.github;

import io.github.svikhyatha.redtrace.analyses.AnalysisResponse;
import io.github.svikhyatha.redtrace.analyses.AnalysisService;
import io.github.svikhyatha.redtrace.analyses.AnalysisStore;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Handles one failed job: download its log, analyze and store it, post a check run. Each job is handled once. */
@Service
class GitHubWebhookService {
    enum Outcome { ANALYZED, ALREADY_STORED }

    private final GitHubApi github;
    private final AnalysisService analyses;
    private final AnalysisStore store;

    GitHubWebhookService(GitHubApi github, AnalysisService analyses, AnalysisStore store) {
        this.github = github;
        this.analyses = analyses;
        this.store = store;
    }

    Outcome handle(WorkflowJobEvent e) {
        // Checked first so that a repeated delivery does not download the log again.
        if (store.hasGitHubJob(e.jobId())) {
            return Outcome.ALREADY_STORED;
        }
        String token = github.installationToken(e.installationId());
        String log = github.jobLog(e.repo(), e.jobId(), token);
        Optional<AnalysisResponse> saved = analyses.analyzeGitHubJob(log, e.runUrl(), e.repo(), e.jobId());
        if (saved.isEmpty()) {
            return Outcome.ALREADY_STORED;
        }
        github.createCheckRun(e.repo(), e.headSha(), CheckRunText.title(saved.get()),
                CheckRunText.summary(saved.get()), token);
        return Outcome.ANALYZED;
    }
}
