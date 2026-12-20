package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Keeps analyses in a list. Ids count up from 1 and the time is fixed. */
class FakeAnalysisStore implements AnalysisStore {
    static final Instant TIME = Instant.parse("2026-12-20T10:00:00Z");
    final List<AnalysisResponse> saved = new ArrayList<>();

    @Override
    public AnalysisResponse save(AnalysisResult result) {
        AnalysisResponse r = AnalysisResponse.from(saved.size() + 1, TIME, result);
        saved.add(r);
        return r;
    }
}
