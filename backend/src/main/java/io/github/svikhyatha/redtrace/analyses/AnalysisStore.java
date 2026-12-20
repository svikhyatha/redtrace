package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import java.util.List;
import java.util.Optional;

/** Where analyses are kept. An interface so that unit tests need no database. */
public interface AnalysisStore {
    /** Most rows a list returns. There is no paging. */
    int MAX_ROWS = 100;

    /** Stores the result and returns it with its new id and creation time. */
    AnalysisResponse save(AnalysisResult result);

    Optional<AnalysisResponse> findById(long id);

    /** Newest first, at most MAX_ROWS. */
    List<AnalysisResponse> findRecent();

    /** Largest group first, at most MAX_ROWS. Analyses without a fingerprint are in no group. */
    List<GroupResponse> findGroups();
}
