package io.github.svikhyatha.redtrace.analyzer.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Every A1 change has a test that it hits (lines copied from the Set B dev logs) and one that it must not fire. */
class AnalyzerV1Test {
    private static final AnalyzerV1 A1 = new AnalyzerV1();
    private static final Analyzer A0 = new Analyzer();
    private static final String MARKER = "##[error]Process completed with exit code 1.";

    private static List<String> log(String... output) {
        List<String> log = new ArrayList<>(List.of("##[group]Run something", "##[endgroup]"));
        log.addAll(List.of(output));
        log.add(MARKER);
        return log;
    }

    private static AnalysisResult step(String... output) {
        return A1.analyzeFull(log(output));
    }

    // change 1 + 2: curl tokens and INFRA patterns (k17, k08, k21)
    @Test
    void curlConnectFailureIsInfra() {
        String l = "curl: (7) Failed to connect to 127.0.0.1 port 9 after 0 ms: Couldn't connect to server";
        AnalysisResult r = step("env:", l);
        assertEquals(FailureClass.INFRA_NETWORK, r.failureClass());
        assertEquals(List.of(l), r.evidence());
        assertEquals(FailureClass.UNKNOWN, A0.analyzeFull(log("env:", l)).failureClass());
    }

    @Test
    void curlHttp5xxIsInfra() {
        String l = "curl: (22) The requested URL returned error: 503";
        AnalysisResult r = step(l);
        assertEquals(FailureClass.INFRA_NETWORK, r.failureClass());
        assertEquals(List.of(l), r.evidence());
    }

    @Test
    void http4xxAndPlainCurlLinesAreNotInfra() {
        assertEquals(FailureClass.UNKNOWN, step("curl: (22) The requested URL returned error: 404").failureClass());
        assertEquals(FailureClass.UNKNOWN, step("curl: (6) something else happened").failureClass());
        assertEquals(FailureClass.UNKNOWN, step("[INFO] Failed to connect to nothing, but this is only info").failureClass());
    }

    // change 3: CONFIG patterns (k09, k30, k29)
    @Test
    void unknownLifecyclePhaseIsConfig() {
        String l = "[ERROR] Unknown lifecycle phase \"verfy\". You must specify a valid lifecycle phase or a goal";
        AnalysisResult r = step("[INFO] start", l, "[ERROR] ", "[ERROR] To see the full stack trace of the errors, re-run Maven with the -e switch.");
        assertEquals(FailureClass.CONFIG_WORKFLOW, r.failureClass());
        assertEquals(List.of(l), r.evidence());
        assertEquals(FailureClass.UNKNOWN, step("[INFO] Unknown lifecycle phase mentioned in a note").failureClass());
    }

    @Test
    void runnerCannotStartProcessIsConfigAndItsMarkerIsEvidence() {
        String marker = "##[error]An error occurred trying to start process '/usr/bin/bash' with working directory "
                + "'/home/runner/work/redtrace-setb/redtrace-setb/nope'. No such file or directory";
        List<String> log = List.of("##[group]Run bash scripts/fetch.sh", "shell: /usr/bin/bash -e {0}", "##[endgroup]", marker);
        AnalysisResult r = A1.analyzeFull(log);
        assertEquals(FailureClass.CONFIG_WORKFLOW, r.failureClass());
        assertEquals(List.of(marker), r.evidence());
        assertEquals(FailureClass.UNKNOWN, A0.analyzeFull(log).failureClass());
    }

    @Test
    void plainExitCodeMarkerAloneIsStillUnknown() {
        AnalysisResult r = step("[INFO] all fine", "something odd happened");
        assertEquals(FailureClass.UNKNOWN, r.failureClass());
        assertEquals(List.of("##[group]Run something", "##[endgroup]", "[INFO] all fine", "something odd happened"), r.evidence());
    }

    // change 5: the line after "<<< ERROR!" (k05)
    @Test
    void exceptionLineAfterTestErrorHeaderIsEvidence() {
        String head = "[ERROR] io.redtrace.setb.TextUtilsTest.initialsOfNullIsEmpty -- Time elapsed: 0.005 s <<< ERROR!";
        String npe = "java.lang.NullPointerException: Cannot invoke \"String.isBlank()\" because \"name\" is null";
        AnalysisResult r = step("[INFO] You have 0 Checkstyle violations.", head, npe, "\tat io.redtrace.setb.TextUtils.initials(TextUtils.java:9)");
        assertEquals(FailureClass.CODE_REGRESSION, r.failureClass());
        assertEquals(List.of(head, npe), r.evidence());
        assertEquals(List.of(head), A0.analyzeFull(log("[INFO] You have 0 Checkstyle violations.", head, npe)).evidence());
    }

    @Test
    void lineAfterHeaderIsNotAddedWhenBlankOrWhenNoHeader() {
        String head = "[ERROR] FooTest.bar -- Time elapsed: 0.1 s <<< FAILURE!";
        assertEquals(List.of(head), step(head, "").evidence());
        assertEquals(List.of("[ERROR] COMPILATION ERROR :"), step("[ERROR] COMPILATION ERROR :", "[ERROR] next line").evidence());
    }

    @Test
    void evidenceKeepsLogOrderAndStaysCapped() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            out.add("[ERROR] T" + i + " -- Time elapsed: 0 s <<< ERROR!");
            out.add("java.lang.IllegalStateException: boom " + i);
        }
        AnalysisResult r = step(out.toArray(new String[0]));
        assertEquals(5, r.evidence().size());
        assertEquals("[ERROR] T0 -- Time elapsed: 0 s <<< ERROR!", r.evidence().get(0));
        assertEquals("java.lang.IllegalStateException: boom 0", r.evidence().get(1));
    }

    // change 6: Checkstyle violation line (k11, k26, k27)
    @Test
    void checkstyleViolationLineIsEvidence() {
        String v = "[ERROR] /home/runner/work/redtrace-setb/redtrace-setb/src/main/java/io/redtrace/setb/Calculator.java:3:8: Unused import - java.util.List. [UnusedImports]";
        String goal = "[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.4.0:check (default) on project redtrace-setb: You have 1 Checkstyle violation";
        AnalysisResult r = step("[INFO] You have 0 Checkstyle violations.", v, goal);
        assertEquals(FailureClass.STATIC_ANALYSIS, r.failureClass());
        assertEquals(List.of(v, goal), r.evidence());
        assertEquals(List.of(goal), A0.analyzeFull(log("[INFO] You have 0 Checkstyle violations.", v, goal)).evidence());
    }

    @Test
    void differentCheckstyleRulesGiveDifferentFingerprints() {
        String goal = "[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.4.0:check (default) on project p";
        String unused = "[ERROR] /home/runner/work/p/p/src/main/java/a/Calculator.java:3:8: Unused import - java.util.List. [UnusedImports]";
        String braces = "[ERROR] /home/runner/work/p/p/src/main/java/a/Calculator.java:21:9: 'if' construct must use '{}'s. [NeedBraces]";
        assertTrue(!step(unused, goal).fingerprint().equals(step(braces, goal).fingerprint()));
        assertEquals(step(unused, goal).fingerprint(), step(unused, goal).fingerprint());
    }

    @Test
    void javacAndOtherFileLineMessagesAreNotCheckstyleViolations() {
        assertEquals(FailureClass.CODE_REGRESSION, step("[ERROR] /x/Foo.java:[3,8] cannot find symbol").failureClass());
        assertEquals(FailureClass.UNKNOWN, step("[WARNING] /x/Foo.java:3:8: Unused import - a.B. [UnusedImports]").failureClass());
        assertEquals(FailureClass.UNKNOWN, step("[ERROR] at Foo.java:12: something [unclosed").failureClass());
    }

    // D-061: the format of the Maven Checkstyle plugin
    @Test
    void checkstylePluginViolationLineIsEvidence() {
        String goal = "[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check (default-cli) on project p: You have 1 Checkstyle violation.";
        for (String v : List.of(
                "[ERROR] src/main/java/a/Cart.java:[31,5] (blocks) NeedBraces: 'if' construct must use '{}'s.",
                "[ERROR] src/main/java/a/Cart.java:[12] (sizes) LineLength: Line is longer than 100 characters (found 120).")) {
            AnalysisResult r = step(v, goal);
            assertEquals(FailureClass.STATIC_ANALYSIS, r.failureClass());
            assertEquals(List.of(v, goal), r.evidence());
        }
    }

    @Test
    void javacLinesAreNotCheckstylePluginViolations() {
        assertEquals(FailureClass.CODE_REGRESSION,
                step("[ERROR] /x/Foo.java:[3,8] incompatible types: String cannot be converted to int").failureClass());
        assertEquals(FailureClass.UNKNOWN, step("[ERROR] /x/Foo.java:[3,8] (see below) Something: else").failureClass());
        assertEquals(FailureClass.UNKNOWN, step("[ERROR] /x/Foo.java:[3,8] class Foo is public: rename").failureClass());
        assertEquals(FailureClass.UNKNOWN, step("[WARNING] src/Foo.java:[31,5] (blocks) NeedBraces: use braces").failureClass());
    }

    // everything A0 already did is unchanged on lines that touch no new rule
    @Test
    void sameAsA0OnOldRuleInputs() {
        List<List<String>> logs = List.of(
                log("[ERROR] Invalid workflow file: .github/workflows/ci.yml#L5"),
                log("[INFO] Building foo", "[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check on project foo: You have 1 Checkstyle violation"),
                log("[ERROR] Failed to execute goal on project foo: Could not resolve dependencies for project foo:jar:1.0"),
                log("java.io.IOException: Server returned HTTP response code: 429 for URL: https://repo.example/x"),
                log("[ERROR] COMPILATION ERROR :", "[ERROR] Foo.java:[3,5] cannot find symbol"),
                log("[ERROR] Tests run: 10, Failures: 1, Errors: 0, Skipped: 0 <<< FAILURE! - in X"),
                log("one", "two", "", "three", "four", "five", "six", "seven"),
                List.of("[INFO] start", "[ERROR] COMPILATION ERROR :"));
        for (List<String> l : logs) {
            AnalysisResult a = A0.analyzeFull(l);
            AnalysisResult b = A1.analyzeFull(l);
            assertEquals(a.failureClass(), b.failureClass(), l.toString());
            assertEquals(a.evidence(), b.evidence(), l.toString());
            assertEquals(a.alsoMatched(), b.alsoMatched(), l.toString());
        }
    }

    @Test
    void nameIsA1AndNullIsRejected() {
        assertEquals("A1", A1.name());
        try {
            A1.analyzeFull(null);
            throw new AssertionError("expected NPE");
        } catch (NullPointerException expected) {
            // ok
        }
    }
}
