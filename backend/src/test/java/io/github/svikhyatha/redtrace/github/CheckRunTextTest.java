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
}
