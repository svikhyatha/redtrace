package io.github.svikhyatha.redtrace.analyzer.baseline;

import java.util.List;
import java.util.Objects;

/** B0: always UNKNOWN, no evidence. Scored on class only. */
public final class AlwaysUnknownBaseline implements Baseline {
    @Override
    public String name() {
        return "B0";
    }

    @Override
    public BaselineResult analyze(List<String> cleanedLines) {
        Objects.requireNonNull(cleanedLines, "cleanedLines");
        return new BaselineResult(FailureClass.UNKNOWN, List.of());
    }
}
