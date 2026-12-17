package io.github.svikhyatha.redtrace.analyzer.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.baseline.Baseline;
import io.github.svikhyatha.redtrace.analyzer.baseline.BaselineResult;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScorerTest {
    /** A baseline that always returns the same result. */
    private record Fixed(BaselineResult result) implements Baseline {
        @Override
        public String name() {
            return "FIXED";
        }

        @Override
        public BaselineResult analyze(List<String> cleanedLines) {
            return result;
        }
    }

    private static SetAJob job(String run, FailureClass label, String phrase, String... lines) {
        return new SetAJob("o/r", run, "job-" + run, label, phrase, List.of(lines));
    }

    private static JobOutcome score(SetAJob job, FailureClass cls, int cap, String... excerpt) {
        return Scorer.run(List.of(job), new Fixed(new BaselineResult(cls, List.of(excerpt))), cap).get(0);
    }

    @Test
    void classCorrectAndEvidenceHit() {
        SetAJob j = job("1", FailureClass.INFRA_NETWORK, "boom X", "a", "[ERROR] boom X", "b");
        JobOutcome o = score(j, FailureClass.INFRA_NETWORK, 1, "[ERROR] boom X");
        assertEquals(Boolean.TRUE, o.classCorrect());
        assertEquals(Boolean.TRUE, o.evidenceHit());
    }

    @Test
    void classWrongAndEvidenceMiss() {
        SetAJob j = job("1", FailureClass.INFRA_NETWORK, "boom X", "a", "[ERROR] boom X");
        JobOutcome o = score(j, FailureClass.CODE_REGRESSION, 1, "a");
        assertEquals(Boolean.FALSE, o.classCorrect());
        assertEquals(Boolean.FALSE, o.evidenceHit());
    }

    @Test
    void baselineWithoutClassHasNullClassCorrect() {
        SetAJob j = job("1", FailureClass.INFRA_NETWORK, "boom", "boom");
        assertNull(score(j, null, 1, "boom").classCorrect());
    }

    @Test
    void jobWithoutPhraseHasNullEvidenceHit() {
        SetAJob j = job("1", FailureClass.UNKNOWN, null, "a");
        JobOutcome o = score(j, FailureClass.UNKNOWN, 1, "a");
        assertNull(o.evidenceHit());
        assertEquals(Boolean.TRUE, o.classCorrect());
    }

    @Test
    void emptyExcerptIsAMiss() {
        SetAJob j = job("1", FailureClass.INFRA_NETWORK, "boom", "boom");
        assertEquals(Boolean.FALSE, score(j, FailureClass.UNKNOWN, 1).evidenceHit());
    }

    @Test
    void phraseSplitAcrossTwoLinesIsNotAHit() {
        SetAJob j = job("1", FailureClass.INFRA_NETWORK, "foo bar", "foo", "bar");
        assertEquals(Boolean.FALSE, score(j, FailureClass.INFRA_NETWORK, 2, "foo", "bar").evidenceHit());
    }

    @Test
    void secondExcerptLineCanHit() {
        SetAJob j = job("1", FailureClass.INFRA_NETWORK, "boom", "x", "boom");
        assertEquals(Boolean.TRUE, score(j, FailureClass.INFRA_NETWORK, 2, "x", "boom").evidenceHit());
    }

    @Test
    void capExceededFails() {
        SetAJob j = job("1", FailureClass.INFRA_NETWORK, "boom", "x", "boom");
        Throwable t = assertThrows(IllegalArgumentException.class,
                () -> score(j, FailureClass.INFRA_NETWORK, 1, "x", "boom"));
        assertTrue(t.getMessage().contains("cap is 1"));
    }

    @Test
    void excerptLineMustBeInTheLog() {
        SetAJob j = job("1", FailureClass.INFRA_NETWORK, "boom", "x");
        Throwable t = assertThrows(IllegalArgumentException.class,
                () -> score(j, FailureClass.INFRA_NETWORK, 1, "invented"));
        assertTrue(t.getMessage().contains("not in the cleaned log"));
    }

    @Test
    void jobsOfOneRunMustShareALabel() {
        SetAJob a = job("1", FailureClass.INFRA_NETWORK, "boom", "boom");
        SetAJob b = new SetAJob("o/r", "1", "other", FailureClass.STATIC_ANALYSIS, "boom", List.of("boom"));
        assertThrows(IllegalArgumentException.class, () -> Scorer.run(List.of(a, b),
                new Fixed(new BaselineResult(FailureClass.UNKNOWN, List.of())), 1));
    }
}
