package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.LogCleaner;
import io.github.svikhyatha.redtrace.analyzer.analysis.AnalyzerV1;
import org.springframework.stereotype.Service;

/** Runs the analyzer on log text. No storage yet. */
@Service
public class AnalysisService {
    private final AnalyzerV1 analyzer = new AnalyzerV1();

    public AnalysisResponse analyze(String log) {
        return AnalysisResponse.from(analyzer.analyzeFull(LogCleaner.cleanLines(log)));
    }
}
