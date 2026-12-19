package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.List;

/**
 * What the analyzer found. fingerprint and failingStep are null when there is none.
 */
public record AnalysisResponse(String failureClass, List<String> alsoMatched, List<String> evidence,
                               String fingerprint, String failingStep) {

    static AnalysisResponse from(AnalysisResult r) {
        return new AnalysisResponse(
                r.failureClass().name(),
                r.alsoMatched().stream().map(FailureClass::name).toList(),
                r.evidence(),
                r.fingerprint().orElse(null),
                r.failingStep());
    }
}
