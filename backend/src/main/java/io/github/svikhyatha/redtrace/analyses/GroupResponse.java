package io.github.svikhyatha.redtrace.analyses;

import java.time.Instant;
import java.util.List;

/**
 * All analyses that share one fingerprint. count is the number of runs, where an analysis without a run link
 * counts as one run. failureClass and evidence come from the newest one,
 * whose id is latestId.
 */
public record GroupResponse(String fingerprint, long count, Instant firstSeen, Instant lastSeen, long latestId,
                            String failureClass, List<String> evidence) {}
