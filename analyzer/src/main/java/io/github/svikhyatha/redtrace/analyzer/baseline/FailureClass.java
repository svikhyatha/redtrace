package io.github.svikhyatha.redtrace.analyzer.baseline;

/** The evaluated failure classes. FLAKY_TEST is a history check, not a log label. */
public enum FailureClass {
    CODE_REGRESSION,
    STATIC_ANALYSIS,
    DEPENDENCY_RESOLUTION,
    INFRA_NETWORK,
    CONFIG_WORKFLOW,
    UNKNOWN
}
