package io.github.svikhyatha.redtrace.analyzer.baseline;

import java.util.List;
import java.util.Objects;

/** B1: evidence only, no class. Excerpt is the first line containing "[ERROR]" (case-sensitive). */
public final class FirstErrorLineBaseline implements Baseline {
    private static final String MARKER = "[ERROR]";

    @Override
    public String name() {
        return "B1";
    }

    @Override
    public BaselineResult analyze(List<String> cleanedLines) {
        Objects.requireNonNull(cleanedLines, "cleanedLines");
        for (String line : cleanedLines) {
            if (line.contains(MARKER)) {
                return new BaselineResult(null, List.of(line));
            }
        }
        return new BaselineResult(null, List.of());
    }
}
