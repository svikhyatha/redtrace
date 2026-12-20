package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;

/** Where analyses are kept. An interface so that unit tests need no database. */
public interface AnalysisStore {
    /** Stores the result and returns it with its new id and creation time. */
    AnalysisResponse save(AnalysisResult result);
}
