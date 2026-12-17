package io.github.svikhyatha.redtrace.analyzer.baseline;

import java.util.List;

/** A baseline reads cleaned log lines (see LogCleaner) and returns a raw result. */
public interface Baseline {
    String name();

    BaselineResult analyze(List<String> cleanedLines);
}
