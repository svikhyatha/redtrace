package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.LogCleaner;
import io.github.svikhyatha.redtrace.analyzer.analysis.AnalyzerV2;
import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/** Runs the analyzer on log text and stores the result. The log itself is not stored. */
@Service
public class AnalysisService {
    private static final Pattern RUN_URL = Pattern.compile(AnalysisRequest.RUN_URL);

    private final AnalyzerV2 analyzer = new AnalyzerV2();
    private final AnalysisStore store;

    public AnalysisService(AnalysisStore store) {
        this.store = store;
    }

    /** runUrl may be null. Links to a job or an attempt are cut to the run, so that one run has one link. */
    public AnalysisResponse analyze(String log, String runUrl) {
        return store.save(run(log), runOnly(runUrl));
    }

    /**
     * Analyzes the log of a GitHub Actions job sent by the GitHub App. A log longer than the limit keeps its end,
     * where the failure is. Empty if this job is already stored.
     */
    public Optional<AnalysisResponse> analyzeGitHubJob(String log, String runUrl, String repo, long jobId) {
        String tail = log.length() > AnalysisRequest.MAX_LOG ? log.substring(log.length() - AnalysisRequest.MAX_LOG) : log;
        return store.saveGitHubJob(run(tail), runOnly(runUrl), repo, jobId);
    }

    private AnalysisResult run(String log) {
        // PostgreSQL text cannot hold the NUL character.
        String text = log.replace("\0", "");
        return analyzer.analyzeFull(LogCleaner.cleanLines(text));
    }

    private static String runOnly(String url) {
        if (url == null) {
            return null;
        }
        Matcher m = RUN_URL.matcher(url);
        return m.lookingAt() ? m.group() : null;
    }
}
