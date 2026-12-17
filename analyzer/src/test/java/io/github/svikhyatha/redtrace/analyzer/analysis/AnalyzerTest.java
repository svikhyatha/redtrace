package io.github.svikhyatha.redtrace.analyzer.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.baseline.BaselineResult;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import io.github.svikhyatha.redtrace.analyzer.fingerprint.Fingerprint;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AnalyzerTest {
    private static final Analyzer A = new Analyzer();
    private static final String MARKER = "##[error]Process completed with exit code 1.";

    private static AnalysisResult run(String... lines) {
        return A.analyzeFull(List.of(lines));
    }

    /** A failing step with the given output lines. */
    private static AnalysisResult step(String... output) {
        List<String> log = new ArrayList<>(List.of("##[group]Run mvn -B verify", "##[endgroup]"));
        log.addAll(List.of(output));
        log.add(MARKER);
        return A.analyzeFull(log);
    }

    @Test
    void configWorkflow() {
        AnalysisResult r = run("Error: Invalid workflow file: .github/workflows/ci.yml#L5");
        assertEquals(FailureClass.CONFIG_WORKFLOW, r.failureClass());
        assertEquals(List.of("Error: Invalid workflow file: .github/workflows/ci.yml#L5"), r.evidence());
        assertEquals(FailureClass.UNKNOWN, run("The workflow ran fine, no problems").failureClass());
    }

    @Test
    void staticAnalysis() {
        String goal = "[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check (check-style) on project foo: You have 1 Checkstyle violation";
        assertEquals(FailureClass.STATIC_ANALYSIS, step("[INFO] Building foo", goal).failureClass());
        assertEquals(List.of(goal), step("[INFO] Building foo", goal).evidence());
    }

    @Test
    void successLinesMentioningTheToolDoNotCount() {
        AnalysisResult r = step("[INFO] You have 0 Checkstyle violations.",
                "[INFO] --- maven-checkstyle-plugin:3.6.0:check (check-style) @ foo ---");
        assertEquals(FailureClass.UNKNOWN, r.failureClass());
    }

    @Test
    void dependencyResolution() {
        String l = "[ERROR] Failed to execute goal on project foo: Could not resolve dependencies for project foo:jar:1.0";
        assertEquals(FailureClass.DEPENDENCY_RESOLUTION, step(l).failureClass());
        assertEquals(FailureClass.UNKNOWN, step("[INFO] Resolving dependencies done").failureClass());
    }

    @Test
    void infraNetwork() {
        String l = "java.io.IOException: Server returned HTTP response code: 429 for URL: https://repo.example/x";
        assertEquals(FailureClass.INFRA_NETWORK, step(l).failureClass());
        assertEquals(FailureClass.INFRA_NETWORK, step("[INFO]     code: 'ETIMEDOUT',").failureClass());
        assertEquals(FailureClass.UNKNOWN, step("[INFO] Too Many Requests handled gracefully").failureClass());
    }

    @Test
    void codeRegression() {
        assertEquals(FailureClass.CODE_REGRESSION, step("[ERROR] COMPILATION ERROR :").failureClass());
        assertEquals(FailureClass.CODE_REGRESSION, step("[ERROR] Foo.java:[3,5] cannot find symbol").failureClass());
        assertEquals(FailureClass.UNKNOWN, step("[INFO] Compiling 12 source files").failureClass());
    }

    @Test
    void priorityPicksTheMostSpecificClassAndReportsTheOthers() {
        AnalysisResult r = step("[ERROR] COMPILATION ERROR :", "java.net.SocketException: Connection reset",
                "[ERROR] You have 1 Checkstyle violation");
        assertEquals(FailureClass.STATIC_ANALYSIS, r.failureClass());
        assertEquals(List.of(FailureClass.INFRA_NETWORK, FailureClass.CODE_REGRESSION), r.alsoMatched());
    }

    @Test
    void singleMatchHasNoOtherClasses() {
        assertTrue(step("[ERROR] COMPILATION ERROR :").alsoMatched().isEmpty());
    }

    @Test
    void onlyTheFailingStepIsSearched() {
        List<String> log = List.of("##[group]Run setup", "[ERROR] Connection refused (retried, ok)", "##[endgroup]",
                "##[group]Run mvn verify", "[ERROR] COMPILATION ERROR :", MARKER, "##[group]Post step",
                "[ERROR] You have 1 Checkstyle violation");
        AnalysisResult r = A.analyzeFull(log);
        assertEquals(FailureClass.CODE_REGRESSION, r.failureClass());
        assertTrue(r.alsoMatched().isEmpty());
        assertEquals("Run mvn verify", r.failingStep());
    }

    @Test
    void wholeLogIsUsedWhenThereIsNoFailingStep() {
        AnalysisResult r = run("[INFO] start", "[ERROR] COMPILATION ERROR :");
        assertEquals(FailureClass.CODE_REGRESSION, r.failureClass());
        assertNull(r.failingStep());
    }

    @Test
    void surefireSummaryLineIsDroppedWhenTheFailingTestIsNamed() {
        String summary = "[ERROR] Tests run: 10, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 0.915 s <<< FAILURE! - in org.apache.zookeeper.server.ServerCnxnFactoryTest";
        String test = "[ERROR] testShed_Small  Time elapsed: 0.1 s  <<< FAILURE!";
        String assertion = "org.opentest4j.AssertionFailedError: expected: <0> but was: <1>";
        AnalysisResult r = step("[INFO] Running org.apache.zookeeper.server.ServerCnxnFactoryTest", summary, test, assertion,
                "[ERROR] Failures: ", "[ERROR]   ServerCnxnFactoryTest.testShed_Small:123 expected: <0> but was: <1>");
        assertEquals(FailureClass.CODE_REGRESSION, r.failureClass());
        assertEquals(List.of(test, assertion), r.evidence());
    }

    @Test
    void summaryLineIsKeptWhenNothingNamesTheTest() {
        String summary = "[ERROR] Tests run: 10, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 0.915 s <<< FAILURE! - in X";
        assertEquals(List.of(summary), step(summary).evidence());
    }

    @Test
    void evidenceIsCappedAtFiveAndDeduplicated() {
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            many.add("[ERROR] cannot find symbol number " + i);
        }
        many.add("[ERROR] cannot find symbol number 0");
        AnalysisResult r = step(many.toArray(new String[0]));
        assertEquals(5, r.evidence().size());
        assertEquals("[ERROR] cannot find symbol number 0", r.evidence().get(0));
        assertEquals("[ERROR] cannot find symbol number 4", r.evidence().get(4));
    }

    @Test
    void unknownReturnsTheLastNonBlankLinesBeforeTheMarker() {
        AnalysisResult r = step("one", "two", "", "three", "four", "five", "six", "seven");
        assertEquals(FailureClass.UNKNOWN, r.failureClass());
        assertEquals(List.of("three", "four", "five", "six", "seven"), r.evidence());
    }

    @Test
    void unknownWithoutAStepUsesTheLastLinesOfTheLog() {
        assertEquals(List.of("a", "b"), run("a", "", "b", "  ").evidence());
    }

    @Test
    void emptyLogIsUnknownWithNoEvidenceAndNoFingerprint() {
        AnalysisResult r = A.analyzeFull(List.of());
        assertEquals(FailureClass.UNKNOWN, r.failureClass());
        assertTrue(r.evidence().isEmpty());
        assertEquals(Optional.empty(), r.fingerprint());
    }

    @Test
    void fingerprintComesFromTheEvidenceLines() {
        AnalysisResult r = step("12:00:01 [ERROR] COMPILATION ERROR :");
        assertEquals(Fingerprint.of(r.evidence()), r.fingerprint());
        assertEquals(step("13:30:59 [ERROR] COMPILATION ERROR :").fingerprint(), r.fingerprint());
    }

    @Test
    void baselineViewReturnsClassAndEvidence() {
        BaselineResult b = A.analyze(List.of("[ERROR] COMPILATION ERROR :"));
        assertEquals(FailureClass.CODE_REGRESSION, b.failureClass());
        assertEquals(List.of("[ERROR] COMPILATION ERROR :"), b.excerpt());
        assertEquals("A0", A.name());
    }
}
