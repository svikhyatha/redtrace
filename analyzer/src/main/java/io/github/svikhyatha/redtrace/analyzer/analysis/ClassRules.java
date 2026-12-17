package io.github.svikhyatha.redtrace.analyzer.analysis;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Draft rules of analyzer v0, written from general Maven and CI knowledge and frozen at the commit
 * that adds them. Case-sensitive substring matching. A line counts only if it also contains a
 * failure token (so "[INFO] You have 0 Checkstyle violations." never counts). Fixed class
 * priority, most specific first.
 */
final class ClassRules {
    private ClassRules() {}

    static final List<String> FAILURE_TOKENS = List.of(
            "ERROR", "Error:", "FAIL", "Exception", "error:", "timed out", "ETIMEDOUT", "ECONNRESET");

    static final List<FailureClass> PRIORITY = List.of(
            FailureClass.CONFIG_WORKFLOW, FailureClass.STATIC_ANALYSIS, FailureClass.DEPENDENCY_RESOLUTION,
            FailureClass.INFRA_NETWORK, FailureClass.CODE_REGRESSION);

    private static final Map<FailureClass, List<String>> PATTERNS = new EnumMap<>(FailureClass.class);

    static {
        PATTERNS.put(FailureClass.CONFIG_WORKFLOW, List.of(
                "Invalid workflow file", "Unrecognized named-value", "Unable to resolve action",
                "Resource not accessible by integration", "The workflow is not valid",
                "Input required and not supplied"));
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
                "502 Bad Gateway", "504 Gateway", "API rate limit exceeded"));
        PATTERNS.put(FailureClass.CODE_REGRESSION, List.of(
                "COMPILATION ERROR", "Compilation failure", "cannot find symbol", "incompatible types",
                "FAILURE!", "<<< ERROR!", "There are test failures", "AssertionFailedError", "AssertionError",
                "Failed tests:", "Tests in error:"));
    }

    static boolean matches(FailureClass c, String line) {
        return hasFailureToken(line) && containsAny(line, PATTERNS.get(c));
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
