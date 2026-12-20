package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Keeps analyses in a list. Ids count up from 1 and the time is fixed. Groups are set by the test. */
class FakeAnalysisStore implements AnalysisStore {
    static final Instant TIME = Instant.parse("2026-12-20T10:00:00Z");
    final List<AnalysisResponse> saved = new ArrayList<>();
    List<GroupResponse> groups = List.of();

    @Override
    public AnalysisResponse save(AnalysisResult result, String runUrl) {
        AnalysisResponse r = AnalysisResponse.from(saved.size() + 1, TIME, result, runUrl);
        saved.add(r);
        return r;
    }

    @Override
    public Optional<AnalysisResponse> findById(long id) {
        return saved.stream().filter(r -> r.id() == id).findFirst();
    }

    @Override
    public List<AnalysisResponse> findRecent() {
        return saved.reversed();
    }

    @Override
    public List<GroupResponse> findGroups() {
        return groups;
    }
}
