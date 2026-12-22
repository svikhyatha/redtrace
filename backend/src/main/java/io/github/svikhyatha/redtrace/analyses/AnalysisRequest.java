package io.github.svikhyatha.redtrace.analyses;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /analyses: the text of one failed CI job log and, if known, the GitHub Actions run it came
 * from. A link to a job or an attempt of that run is accepted too.
 */
public record AnalysisRequest(@NotBlank @Size(max = MAX_LOG) String log,
                              @Size(max = 500) @Pattern(regexp = RUN_URL + "([/?#].*)?") String runUrl) {
    /** Longest log in characters. */
    public static final int MAX_LOG = 1_000_000;
    static final String RUN_URL = "https://github\\.com/[\\w.-]+/[\\w.-]+/actions/runs/\\d+";
}
