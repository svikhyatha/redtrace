package io.github.svikhyatha.redtrace.analyzer.baseline;

import java.util.List;
import java.util.Objects;

/**
 * Raw result of one baseline on one job log.
 *
 * @param failureClass predicted class, or null when the baseline predicts no class (B1)
 * @param excerpt evidence lines (cleaned), possibly empty
 */
public record BaselineResult(FailureClass failureClass, List<String> excerpt) {
    public BaselineResult {
        Objects.requireNonNull(excerpt, "excerpt");
        excerpt = List.copyOf(excerpt);
    }
}
