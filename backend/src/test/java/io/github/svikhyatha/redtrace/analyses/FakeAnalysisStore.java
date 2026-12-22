package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Keeps analyses in a list. Ids count up from 1 and the time is fixed. Groups are set by the test. */
public class FakeAnalysisStore implements AnalysisStore {
    static final Instant TIME = Instant.parse("2026-12-20T10:00:00Z");
    public final List<AnalysisResponse> saved = new ArrayList<>();
    List<GroupResponse> groups = List.of();
    /** GitHub job id to the repository it was stored for. */
    public final Map<Long, String> gitHubJobs = new HashMap<>();
    private final Map<Long, AnalysisResponse> byJob = new HashMap<>();

    @Override
    public AnalysisResponse save(AnalysisResult result, String runUrl) {
        AnalysisResponse r = AnalysisResponse.from(saved.size() + 1, TIME, result, runUrl);
        saved.add(r);
        return r;
    }

    @Override
    public Optional<AnalysisResponse> findGitHubJob(long jobId) {
        return Optional.ofNullable(byJob.get(jobId));
    }

    @Override
    public Optional<AnalysisResponse> saveGitHubJob(AnalysisResult result, String runUrl, String repo, long jobId) {
        if (gitHubJobs.containsKey(jobId)) {
            return Optional.empty();
        }
        gitHubJobs.put(jobId, repo);
        AnalysisResponse r = save(result, runUrl);
        byJob.put(jobId, r);
        return Optional.of(r);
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
