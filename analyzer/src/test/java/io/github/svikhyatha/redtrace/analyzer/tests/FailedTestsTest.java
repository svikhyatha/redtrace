package io.github.svikhyatha.redtrace.analyzer.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Lines are in the format Surefire 3.x prints on GitHub Actions (checked on dev case k13 and on a local run with
 * made-up test names); none of them come from the flaky-test evaluation cases.
 */
class FailedTestsTest {

    private static String log(String... lines) {
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            text.append("2026-12-24T10:00:00.1234567Z ").append(line).append('\n');
        }
        return text.toString();
    }

    @Test
    void readsAssertionFailuresAndErrors() {
        String text = log(
                "[INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0, Time elapsed: 0.035 s -- in a.b.TextTest",
                "[ERROR] Tests run: 4, Failures: 1, Errors: 1, Skipped: 0, Time elapsed: 0.018 s <<< FAILURE! -- in a.b.CalcTest",
                "[ERROR] a.b.CalcTest.addsNumbers -- Time elapsed: 0.009 s <<< FAILURE!",
                "org.opentest4j.AssertionFailedError: expected: <5> but was: <-1>",
                "[ERROR] a.b.CalcTest.parsesInput -- Time elapsed: 0.004 s <<< ERROR!",
                "java.lang.NumberFormatException: For input string: \"\"");
        assertEquals(List.of("a.b.CalcTest.addsNumbers", "a.b.CalcTest.parsesInput"), FailedTests.from(text));
    }

    @Test
    void aTimeoutInsideATestCounts() {
        String text = log("[ERROR] a.b.SlowTest.answers -- Time elapsed: 0.265 s <<< ERROR!",
                "java.util.concurrent.TimeoutException: answers() timed out after 200 milliseconds");
        assertEquals(List.of("a.b.SlowTest.answers"), FailedTests.from(text));
    }

    @Test
    void keepsParameterizedIndexAndNestedClass() {
        String text = log(
                "[ERROR] a.b.ShapeTest.readsDigits(String)[3] -- Time elapsed: 0.014 s <<< FAILURE!",
                "[ERROR] a.b.ShapeTest$Inner.deepCheck -- Time elapsed: 0.004 s <<< FAILURE!");
        assertEquals(List.of("a.b.ShapeTest.readsDigits(String)[3]", "a.b.ShapeTest$Inner.deepCheck"),
                FailedTests.from(text));
    }

    @Test
    void readsTheOlderSurefireFormat() {
        String text = log("[ERROR] addsNumbers(a.b.CalcTest)  Time elapsed: 0.009 s  <<< FAILURE!",
                "[ERROR] readsFile(a.b.IoTest)  Time elapsed: 0.1 sec  <<< ERROR!");
        assertEquals(List.of("a.b.CalcTest.addsNumbers", "a.b.IoTest.readsFile"), FailedTests.from(text));
    }

    @Test
    void usesTheSummaryOnlyWhenThereAreNoPerTestLines() {
        String summaryOnly = log(
                "[ERROR] Failures: ",
                "[ERROR]   ShapeTest$Inner.deepCheck:25 expected: <1> but was: <2>",
                "[ERROR]   ShapeTest.readsDigits:18 expected: <1> but was: <0>",
                "[ERROR] Errors: ",
                "[ERROR]   ShapeTest.slowOne \u00bb Timeout slowOne() timed out after 200 milliseconds",
                "[ERROR] Tests run: 16, Failures: 2, Errors: 1, Skipped: 0",
                "[ERROR]   Not.aTest after the list");
        assertEquals(List.of("ShapeTest$Inner.deepCheck", "ShapeTest.readsDigits", "ShapeTest.slowOne"),
                FailedTests.from(summaryOnly));

        String both = summaryOnly + log("[ERROR] a.b.ShapeTest.readsDigits(String)[3] -- Time elapsed: 0.01 s <<< FAILURE!");
        assertEquals(List.of("a.b.ShapeTest.readsDigits(String)[3]"), FailedTests.from(both));
    }

    @Test
    void aFailureOutsideTheTestsHasNoTestNames() {
        String network = log("curl: (7) Failed to connect to example.com port 443: Connection refused",
                "##[error]Process completed with exit code 7.");
        String dependency = log("[ERROR] Failed to execute goal on project app: Could not resolve dependencies",
                "[ERROR] Tests run: 0, Failures: 0, Errors: 0, Skipped: 0");
        assertEquals(List.of(), FailedTests.from(network));
        assertEquals(List.of(), FailedTests.from(dependency));
    }

    @Test
    void ignoresWarningsRepeatsAndColors() {
        String text = log(
                "[WARNING] a.b.FlakeTest.once -- Time elapsed: 0.01 s <<< FAILURE!",
                "\u001B[1;31m[ERROR]\u001B[m a.b.CalcTest.addsNumbers -- Time elapsed: 0.009 s <<< FAILURE!",
                "[ERROR] a.b.CalcTest.addsNumbers -- Time elapsed: 0.009 s <<< FAILURE!");
        assertEquals(List.of("a.b.CalcTest.addsNumbers"), FailedTests.from(text));
    }

    @Test
    void stopsAtTheLimit() {
        String[] lines = new String[FailedTests.MAX_TESTS + 20];
        for (int i = 0; i < lines.length; i++) {
            lines[i] = "[ERROR] a.b.ManyTest.case" + i + " -- Time elapsed: 0.001 s <<< FAILURE!";
        }
        List<String> names = FailedTests.from(log(lines));
        assertEquals(FailedTests.MAX_TESTS, names.size());
        assertEquals("a.b.ManyTest.case0", names.get(0));
    }

    @Test
    void refusesNull() {
        assertThrows(NullPointerException.class, () -> FailedTests.from(null));
    }
}
