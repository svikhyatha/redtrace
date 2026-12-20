package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.LogCleaner;
import io.github.svikhyatha.redtrace.analyzer.analysis.AnalyzerV1;
import org.springframework.stereotype.Service;

/** Runs the analyzer on log text and stores the result. The log itself is not stored. */
@Service
public class AnalysisService {
    private final AnalyzerV1 analyzer = new AnalyzerV1();
    private final AnalysisStore store;

    public AnalysisService(AnalysisStore store) {
        this.store = store;
    }

    public AnalysisResponse analyze(String log) {
        // PostgreSQL text cannot hold the NUL character.
        String text = log.replace("\0", "");
        return store.save(analyzer.analyzeFull(LogCleaner.cleanLines(text)));
    }
}
