package io.github.svikhyatha.redtrace.analyses;

import java.time.Instant;
import java.util.List;

/**
 * All analyses that share one fingerprint. failureClass and evidence come from the newest one,
 * whose id is latestId.
 */
public record GroupResponse(String fingerprint, long count, Instant firstSeen, Instant lastSeen, long latestId,
                            String failureClass, List<String> evidence) {}
