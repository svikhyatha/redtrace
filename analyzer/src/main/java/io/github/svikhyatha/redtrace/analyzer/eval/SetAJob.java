package io.github.svikhyatha.redtrace.analyzer.eval;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.List;
import java.util.Objects;

/**
 * One Set A job, ready to score.
 *
 * @param phrase gold evidence phrase, or null when the job is not scored for evidence
 * @param cleanedLines the job log after LogCleaner (BOM removed first)
 */
public record SetAJob(String repo, String runId, String jobName, FailureClass label,
                      String phrase, List<String> cleanedLines) {
    public SetAJob {
        Objects.requireNonNull(repo, "repo");
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(jobName, "jobName");
        Objects.requireNonNull(label, "label");
        cleanedLines = List.copyOf(cleanedLines);
    }
}
