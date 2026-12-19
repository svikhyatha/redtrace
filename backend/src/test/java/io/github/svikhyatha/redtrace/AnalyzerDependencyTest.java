package io.github.svikhyatha.redtrace;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.svikhyatha.redtrace.analyzer.LogCleaner;
import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import io.github.svikhyatha.redtrace.analyzer.analysis.AnalyzerV1;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import org.junit.jupiter.api.Test;

/** Proves the backend build can see and call the analyzer module. */
class AnalyzerDependencyTest {
    @Test
    void analyzerIsUsableFromTheBackend() {
        String log = "##[group]Run bash scripts/fetch.sh\n"
                + "curl: (22) The requested URL returned error: 503\n"
                + "##[error]Process completed with exit code 22.\n";
        AnalysisResult r = new AnalyzerV1().analyzeFull(LogCleaner.cleanLines(log));
        assertEquals(FailureClass.INFRA_NETWORK, r.failureClass());
        assertEquals("curl: (22) The requested URL returned error: 503", r.evidence().get(0));
    }
}
