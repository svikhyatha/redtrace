package io.github.svikhyatha.redtrace.analyzer.analysis;

import java.util.List;
import java.util.Optional;

/**
 * The failing step of a GitHub Actions job log: the lines from the start of the step (the last
 * "##[group]Run " line before the failure marker) up to and including the failure marker.
 * The marker is the first "##[error]Process completed with exit code" line, or else the first
 * "##[error]" line. Without a marker there is no failing step and callers use the whole log.
 *
 * @param stepName text after "##[group]" of the step start, or null when no step start was found
 * @param lines region lines, the marker is the last one
 */
public record FailingStep(String stepName, List<String> lines) {
    private static final String GROUP_RUN = "##[group]Run ";
    private static final String ERROR = "##[error]";
    private static final String EXIT_MARKER = "##[error]Process completed with exit code";

    public FailingStep {
        lines = List.copyOf(lines);
    }

    public static Optional<FailingStep> find(List<String> cleanedLines) {
        int marker = indexOfFirst(cleanedLines, EXIT_MARKER);
        if (marker < 0) {
            marker = indexOfFirst(cleanedLines, ERROR);
        }
        if (marker < 0) {
            return Optional.empty();
        }
        int group = -1;
        for (int i = marker - 1; i >= 0; i--) {
            if (cleanedLines.get(i).startsWith(GROUP_RUN)) {
                group = i;
                break;
            }
        }
        String name = group < 0 ? null : cleanedLines.get(group).substring("##[group]".length()).strip();
        return Optional.of(new FailingStep(name, cleanedLines.subList(Math.max(group, 0), marker + 1)));
    }

    private static int indexOfFirst(List<String> lines, String prefix) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith(prefix)) {
                return i;
            }
        }
        return -1;
    }
}
