package io.github.svikhyatha.redtrace.analyzer.analysis;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Full result of the analyzer for one log.
 *
 * @param alsoMatched other classes with at least one matching line in the failing step, in priority order
 * @param evidence the evidence lines, taken from the cleaned log
 * @param fingerprint empty when there is no evidence
 * @param failingStep text of the failing step header, or null when none was found
 */
public record AnalysisResult(FailureClass failureClass, List<FailureClass> alsoMatched, List<String> evidence,
                             Optional<String> fingerprint, String failingStep) {
    public AnalysisResult {
        Objects.requireNonNull(failureClass, "failureClass");
        alsoMatched = List.copyOf(alsoMatched);
        evidence = List.copyOf(evidence);
        Objects.requireNonNull(fingerprint, "fingerprint");
    }
}
