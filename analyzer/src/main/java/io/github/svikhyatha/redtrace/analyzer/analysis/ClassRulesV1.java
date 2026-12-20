package io.github.svikhyatha.redtrace.analyzer.analysis;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Rules of analyzer v1 ("A1"). Same matching as {@link ClassRules} (A0, kept unchanged so its
 * recorded results stay reproducible), plus additions that were each motivated by a miss on the
 * Set B development split only (see docs/DECISIONS.md, D-049):
 * <ul>
 *   <li>failure tokens "##[error]" and "curl: (" (k29, k17)</li>
 *   <li>CONFIG_WORKFLOW: "Unknown lifecycle phase" (k09, k30), "with working directory" (k29)</li>
 *   <li>STATIC_ANALYSIS: a Checkstyle violation line, e.g. "[ERROR] /x/Foo.java:3:8: Unused import - a.B. [UnusedImports]"
 *       (k11, k26, k27)</li>
 *   <li>INFRA_NETWORK: "Failed to connect to" (k17), "returned error: 5" (k08, k21)</li>
 * </ul>
 * One more addition came from a made-up example log, not from a dev miss (D-061): the second Checkstyle
 * format, e.g. "[ERROR] src/Foo.java:[31,5] (blocks) NeedBraces: message".
 * Nothing was added from the held-out split.
 */
final class ClassRulesV1 {
    private ClassRulesV1() {}

    static final List<String> FAILURE_TOKENS = List.of(
            "ERROR", "Error:", "FAIL", "Exception", "error:", "timed out", "ETIMEDOUT", "ECONNRESET",
            "##[error]", "curl: (");

    static final List<FailureClass> PRIORITY = ClassRules.PRIORITY;

    /** File:line:col: message [RuleName] as printed by Checkstyle. Javac's "File.java:[3,8]" does not match. */
    private static final Pattern CHECKSTYLE_VIOLATION =
            Pattern.compile("\\.java:\\d+(?::\\d+)?: .+ \\[[A-Za-z0-9]+\\]\\s*$");

    /** File:[line,col] (category) RuleName: message, as printed by the Maven plugin. Javac has no "(category) RuleName:". */
    private static final Pattern CHECKSTYLE_PLUGIN_VIOLATION =
            Pattern.compile("\\.java:\\[\\d+(?:,\\d+)?\\] \\([a-z]+\\) [A-Z][A-Za-z0-9]*: ");

    private static final Map<FailureClass, List<String>> PATTERNS = new EnumMap<>(FailureClass.class);

    static {
        PATTERNS.put(FailureClass.CONFIG_WORKFLOW, List.of(
                "Invalid workflow file", "Unrecognized named-value", "Unable to resolve action",
                "Resource not accessible by integration", "The workflow is not valid",
                "Input required and not supplied",
                "Unknown lifecycle phase", "with working directory"));
        PATTERNS.put(FailureClass.STATIC_ANALYSIS, List.of(
                "Checkstyle violation", "Failed during checkstyle execution",
                "Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin",
                "Failed to execute goal org.apache.maven.plugins:maven-pmd-plugin",
                "Failed to execute goal com.github.spotbugs:spotbugs-maven-plugin",
                "Failed to execute goal com.diffplug.spotless:spotless-maven-plugin",
                "Failed to execute goal org.apache.rat:apache-rat-plugin",
                "Too many files with unapproved license"));
        PATTERNS.put(FailureClass.DEPENDENCY_RESOLUTION, List.of(
                "Could not resolve dependencies", "Could not find artifact", "Failed to collect dependencies",
                "Non-resolvable parent POM", "npm ERR! code E404", "npm ERR! code ERESOLVE",
                "No matching version found for", "No matching distribution found for",
                "Could not resolve all dependencies"));
        PATTERNS.put(FailureClass.INFRA_NETWORK, List.of(
                "HTTP response code: 429", "Too Many Requests", "ETIMEDOUT", "ECONNRESET", "Read timed out",
                "Connect timed out", "Connection timed out", "Connection reset", "Connection refused",
                "Temporary failure in name resolution", "UnknownHostException", "503 Service Unavailable",
                "502 Bad Gateway", "504 Gateway", "API rate limit exceeded",
                "Failed to connect to", "returned error: 5"));
        PATTERNS.put(FailureClass.CODE_REGRESSION, List.of(
                "COMPILATION ERROR", "Compilation failure", "cannot find symbol", "incompatible types",
                "FAILURE!", "<<< ERROR!", "There are test failures", "AssertionFailedError", "AssertionError",
                "Failed tests:", "Tests in error:"));
    }

    static boolean matches(FailureClass c, String line) {
        if (!hasFailureToken(line)) {
            return false;
        }
        if (containsAny(line, PATTERNS.get(c))) {
            return true;
        }
        return c == FailureClass.STATIC_ANALYSIS
                && (CHECKSTYLE_VIOLATION.matcher(line).find() || CHECKSTYLE_PLUGIN_VIOLATION.matcher(line).find());
    }

    static boolean hasFailureToken(String line) {
        return containsAny(line, FAILURE_TOKENS);
    }

    private static boolean containsAny(String line, List<String> needles) {
        for (String s : needles) {
            if (line.contains(s)) {
                return true;
            }
        }
        return false;
    }
}
