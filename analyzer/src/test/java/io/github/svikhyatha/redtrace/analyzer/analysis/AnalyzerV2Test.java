package io.github.svikhyatha.redtrace.analyzer.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Every A2 change has a test that it hits (lines from the Set B logs) and one that it must not fire. */
class AnalyzerV2Test {
    private static final AnalyzerV2 A2 = new AnalyzerV2();
    private static final AnalyzerV1 A1 = new AnalyzerV1();

    private static List<String> log(String... output) {
        List<String> log = new ArrayList<>(List.of("##[group]Run something", "##[endgroup]"));
        log.addAll(List.of(output));
        log.add("##[error]Process completed with exit code 1.");
        return log;
    }

    private static AnalysisResult step(String... output) {
        return A2.analyzeFull(log(output));
    }

    private static List<String> action(String name, String marker) {
        return List.of("##[group]Run " + name, "with:", "##[endgroup]", "Trying to resolve the latest version from remote", marker);
    }

    // k10, k14, k24
    @Test
    void curlNetworkExitCodesAreInfra() {
        for (String l : List.of(
                "curl: (28) Operation timed out after 3002 milliseconds with 0 bytes received",
                "curl: (6) Could not resolve host: artifacts.example.invalid",
                "curl: (28) Some other timeout wording")) {
            AnalysisResult r = step("env:", l);
            assertEquals(FailureClass.INFRA_NETWORK, r.failureClass(), l);
            assertEquals(List.of(l), r.evidence());
            assertEquals(FailureClass.UNKNOWN, A1.analyzeFull(log("env:", l)).failureClass());
        }
    }

    @Test
    void otherCurlCodesAreNotInfra() {
        for (String l : List.of(
                "curl: (22) The requested URL returned error: 404",
                "curl: (3) URL rejected: Malformed input to a URL function",
                "curl: (60) SSL certificate problem: unable to get local issuer certificate",
                "the docs mention curl: (28) as an example")) {
            assertEquals(FailureClass.UNKNOWN, step(l).failureClass(), l);
        }
    }

    @Test
    void networkPhrasesCountWithoutCurlButNotInInfoOrWarningLines() {
        assertEquals(FailureClass.INFRA_NETWORK, step("wget: Could not resolve host: files.example.invalid").failureClass());
        for (String p : List.of("[INFO]", "[DEBUG]", "[WARNING]", "[WARN]", "##[warning]")) {
            assertEquals(FailureClass.UNKNOWN, step(p + " Could not resolve host: x, trying again").failureClass(), p);
        }
    }

    // k16
    @Test
    void unresolvablePluginLineIsEvidence() {
        String plugin = "[ERROR] Plugin org.apache.maven.plugins:maven-surefire-plugin:9.9.9 or one of its dependencies could not be resolved:";
        String missing = "[ERROR] \tCould not find artifact org.apache.maven.plugins:maven-surefire-plugin:jar:9.9.9 in central (https://repo.maven.apache.org/maven2)";
        AnalysisResult r = step(plugin, missing);
        assertEquals(FailureClass.DEPENDENCY_RESOLUTION, r.failureClass());
        assertEquals(List.of(plugin, missing), r.evidence());
        assertEquals(FailureClass.UNKNOWN, step("[INFO] x or one of its dependencies could not be resolved").failureClass());
    }

    // k02
    @Test
    void symbolLineAfterCannotFindSymbolIsEvidence() {
        String head = "[ERROR] COMPILATION ERROR :";
        String err = "[ERROR] /x/Inventory.java:[16,21] cannot find symbol";
        String symbol = "symbol:   method getOrDefualt(java.lang.String,int)";
        assertEquals(List.of(head, err, symbol), step(head, err, symbol, "location: variable stock").evidence());
        assertEquals(List.of(err, "[ERROR]   " + symbol), step(err, "[ERROR]   " + symbol).evidence());
        assertEquals(List.of(err), step(err, "[INFO] 1 error").evidence());
    }

    // k03, k12
    @Test
    void setupActionErrorIsConfig() {
        String marker = "##[error]Could not find satisfied version for SemVer '99'.";
        List<String> log = action("actions/setup-java@v4", marker);
        AnalysisResult r = A2.analyzeFull(log);
        assertEquals(FailureClass.CONFIG_WORKFLOW, r.failureClass());
        assertEquals(List.of(marker), r.evidence());
        assertEquals(FailureClass.UNKNOWN, A1.analyzeFull(log).failureClass());
    }

    @Test
    void setupRuleNeedsASetupActionItsOwnErrorAndNoNetworkWording() {
        assertEquals(FailureClass.UNKNOWN, A2.analyzeFull(action("actions/checkout@v4", "##[error]Something is wrong")).failureClass());
        assertEquals(FailureClass.UNKNOWN, A2.analyzeFull(action("bash setup.sh", "##[error]Something is wrong")).failureClass());
        assertEquals(FailureClass.UNKNOWN,
                A2.analyzeFull(action("actions/setup-java@v4", "##[error]Process completed with exit code 1.")).failureClass());
        for (String net : List.of("##[error]connect ETIMEDOUT 10.0.0.1:443", "##[error]read ECONNRESET")) {
            assertEquals(FailureClass.INFRA_NETWORK, A2.analyzeFull(action("actions/setup-java@v4", net)).failureClass(), net);
        }
        for (String net : List.of("##[error]getaddrinfo ENOTFOUND api.example.invalid", "##[error]fetch failed",
                "##[error]Unexpected HTTP status code 500", "##[error]Request timeout: /manifest")) {
            assertEquals(FailureClass.UNKNOWN, A2.analyzeFull(action("actions/setup-java@v4", net)).failureClass(), net);
        }
    }

    @Test
    void sameAsA1WhenNoNewRuleApplies() {
        for (List<String> l : List.of(
                log("[ERROR] Unknown lifecycle phase \"verfy\". You must specify a valid lifecycle phase"),
                log("[ERROR] /x/Foo.java:3:8: Unused import - a.B. [UnusedImports]"),
                log("curl: (22) The requested URL returned error: 503"),
                log("[ERROR] FooTest.bar -- Time elapsed: 0.1 s <<< FAILURE!", "expected: <1> but was: <2>"),
                log("one", "two", "", "three", "four", "five", "six", "seven"),
                List.of("[INFO] start", "[ERROR] COMPILATION ERROR :"))) {
            assertEquals(A1.analyzeFull(l), A2.analyzeFull(l));
        }
        assertEquals("A2", A2.name());
        assertNotEquals(A1.name(), A2.name());
    }
}
