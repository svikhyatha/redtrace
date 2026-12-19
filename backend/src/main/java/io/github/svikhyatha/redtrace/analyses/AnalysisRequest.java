package io.github.svikhyatha.redtrace.analyses;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /analyses: the text of one failed CI job log. */
public record AnalysisRequest(@NotBlank @Size(max = 1_000_000) String log) {}
