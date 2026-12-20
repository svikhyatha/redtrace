package io.github.svikhyatha.redtrace.analyzer.analysis;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Rules of analyzer v2 ("A2"): everything {@link ClassRulesV1} matches, plus additions that were each
 * motivated by an A1 miss on Set B (see docs/DECISIONS.md, D-064):
 * <ul>
 *   <li>INFRA_NETWORK: curl's documented exit codes for connection and transfer failures (k10, k14, k24)</li>
 *   <li>INFRA_NETWORK: "Could not resolve host" and "Operation timed out", also without a failure token
 *       (k24, k10, k14)</li>
 *   <li>DEPENDENCY_RESOLUTION: "or one of its dependencies could not be resolved" (k16)</li>
 *   <li>CONFIG_WORKFLOW: a setup action that stops with its own error (k03, k12), see {@link AnalyzerV2}</li>
 * </ul>
 * Nothing was added because of a Set C fault.
 */
final class ClassRulesV2 {
    private ClassRulesV2() {}

    static final List<FailureClass> PRIORITY = ClassRules.PRIORITY;

    /**
     * From the exit code list in the curl manual: 5 and 6 resolve proxy or host, 7 connect, 16 and 92 HTTP/2,
     * 18 partial file, 28 timeout, 52 empty reply, 55 send, 56 receive. Code 22 (HTTP status of 400 or more)
     * is not here: only a 5xx status is temporary, and ClassRulesV1 already handles that.
     */
    private static final Pattern CURL_NETWORK = Pattern.compile("^curl: \\((?:5|6|7|16|18|28|52|55|56|92)\\) ");

    private static final List<String> NETWORK_PHRASES = List.of("Could not resolve host", "Operation timed out");

    private static final List<String> NOT_A_FAILURE = List.of("[INFO]", "[DEBUG]", "[WARNING]", "[WARN]", "##[warning]");

    /** Wording of a setup action that failed on the network, which is not a configuration problem. */
    private static final Pattern NETWORK_WORDING = Pattern.compile(
            "timed? ?out|ECONN|ENOTFOUND|EAI_AGAIN|getaddrinfo|socket|rate limit|status code|fetch failed|network",
            Pattern.CASE_INSENSITIVE);

    static boolean matches(FailureClass c, String line) {
        if (ClassRulesV1.matches(c, line)) {
            return true;
        }
        return switch (c) {
            case INFRA_NETWORK -> CURL_NETWORK.matcher(line).find()
                    || (NOT_A_FAILURE.stream().noneMatch(line::startsWith)
                            && NETWORK_PHRASES.stream().anyMatch(line::contains));
            case DEPENDENCY_RESOLUTION -> ClassRulesV1.hasFailureToken(line)
                    && line.contains("or one of its dependencies could not be resolved");
            default -> false;
        };
    }

    /** True when a "Run actions/setup-..." step ended with the action's own error, not an exit code. */
    static boolean setupActionError(String stepName, String marker) {
        return stepName != null && stepName.startsWith("Run actions/setup-")
                && marker.startsWith("##[error]") && !marker.startsWith("##[error]Process completed")
                && !NETWORK_WORDING.matcher(marker).find();
    }
}
