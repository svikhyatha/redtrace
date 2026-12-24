package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyses.AnalysisResponse;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class CheckRunTextTest {
    private static AnalysisResponse analysis(String cls, List<String> evidence, String step) {
        return new AnalysisResponse(12, Instant.EPOCH, cls, List.of(), evidence, "abcdef0123456789", step, null);
    }

    @Test
    void evidenceIsInsideOneCodeBlockThatCannotBeClosedFromTheLog() {
        String s = CheckRunText.summary(analysis("CODE_REGRESSION",
                List.of("```", "<script>alert(1)</script>", "[ERROR] expected: <1> but was: <2>"), "Run mvn `x`"));
        assertEquals(4, s.split("```", -1).length - 1, s);
        assertTrue(s.contains("'''"));
        assertTrue(s.contains("Run mvn 'x'"));
        assertTrue(s.contains("[ERROR] expected: <1> but was: <2>"));
        assertTrue(s.contains("Fingerprint `abcdef012345`"));
        assertTrue(s.contains("Redtrace analysis 12"));
        assertEquals("CODE_REGRESSION", CheckRunText.title(analysis("CODE_REGRESSION", List.of(), null)));
    }

    @Test
    void unknownSaysNoRuleMatchedAndLongLinesAreCut() {
        AnalysisResponse a = analysis("UNKNOWN", List.of("y".repeat(5000)), null);
        assertEquals("No rule matched", CheckRunText.title(a));
        String s = CheckRunText.summary(a);
        assertTrue(s.contains("No rule matched. The last lines"));
        assertTrue(s.contains("[cut]"));
        assertFalse(s.contains("y".repeat(1001)));
        assertFalse(s.contains("Failed step"));
    }

    @Test
    void flakyTitleUsesTheShortNameOrACount() {
        assertEquals("Flaky test: CalcTest$Inner.adds(String)[3]",
                CheckRunText.flakyTitle(java.util.Map.of("a.b.CalcTest$Inner.adds(String)[3]", 1)));
        java.util.Map<String, Integer> two = new java.util.LinkedHashMap<>();
        two.put("a.B.x", 1);
        two.put("a.C.y", 2);
        assertEquals("2 flaky tests", CheckRunText.flakyTitle(two));
        String s = CheckRunText.flakySummary(two);
        assertTrue(s.contains("- `a.B.x` failed 1 time, passed on re-run"), s);
        assertTrue(s.contains("- `a.C.y` failed 2 times, passed on re-run"), s);
        assertTrue(s.contains("neutral"));
    }

    @Test
    void aTestNameCannotCloseItsCodeSpan() {
        String s = CheckRunText.flakySummary(java.util.Map.of("a.B.x`injected`", 1));
        assertFalse(s.contains("x`injected"));
    }

    @Test
    void theKnownFlakyNoteComesFirstOnlyWhenThereIsOne() {
        AnalysisResponse a = analysis("CODE_REGRESSION", List.of("[ERROR] a.B.x -- Time elapsed: 0.1 s <<< FAILURE!"), null);
        assertEquals(CheckRunText.summary(a), CheckRunText.summary(a, List.of()));
        String s = CheckRunText.summary(a, List.of(new io.github.svikhyatha.redtrace.flaky.FlakyTest("o/r", "a.B.x", 1, 1,
                Instant.EPOCH, "https://github.com/o/r/actions/runs/1")));
        assertTrue(s.startsWith("**This test has been flaky before. A re-run may help, but this could still be a real bug.**"), s);
        assertTrue(s.contains("`a.B.x`: failed 1 time, passed on re-run (1 run)"), s);
        assertTrue(s.endsWith(CheckRunText.summary(a)));
    }
}
