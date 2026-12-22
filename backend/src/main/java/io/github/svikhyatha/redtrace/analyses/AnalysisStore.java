package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import java.util.List;
import java.util.Optional;

/** Where analyses are kept. An interface so that unit tests need no database. */
public interface AnalysisStore {
    /** Most rows a list returns. There is no paging. */
    int MAX_ROWS = 100;

    /** Stores the result and returns it with its new id and creation time. runUrl may be null. */
    AnalysisResponse save(AnalysisResult result, String runUrl);

    /** The stored analysis of this GitHub Actions job, if there is one. */
    Optional<AnalysisResponse> findGitHubJob(long jobId);

    /** Stores the analysis of a GitHub Actions job. Empty if that job is already stored: one job is stored once. */
    Optional<AnalysisResponse> saveGitHubJob(AnalysisResult result, String runUrl, String repo, long jobId);

    Optional<AnalysisResponse> findById(long id);

    /** Newest first, at most MAX_ROWS. */
    List<AnalysisResponse> findRecent();

    /**
     * Largest group first, at most MAX_ROWS. Analyses without a fingerprint are in no group.
     * A run counts once per group, and an analysis without a run link counts on its own.
     */
    List<GroupResponse> findGroups();
}
