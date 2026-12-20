package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.time.Instant;
import java.util.List;

/**
 * One stored analysis. fingerprint, failingStep and runUrl are null when there is none.
 */
public record AnalysisResponse(long id, Instant createdAt, String failureClass, List<String> alsoMatched,
                               List<String> evidence, String fingerprint, String failingStep,
                               String runUrl) {

    static AnalysisResponse from(long id, Instant createdAt, AnalysisResult r, String runUrl) {
        return new AnalysisResponse(
                id,
                createdAt,
                r.failureClass().name(),
                r.alsoMatched().stream().map(FailureClass::name).toList(),
                r.evidence(),
                r.fingerprint().orElse(null),
                r.failingStep(),
                runUrl);
    }
}
