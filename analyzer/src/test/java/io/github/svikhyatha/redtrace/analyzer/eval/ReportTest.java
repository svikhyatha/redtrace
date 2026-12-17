package io.github.svikhyatha.redtrace.analyzer.eval;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.baseline.BaselineResult;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class ReportTest {
    private static JobOutcome o(String run, FailureClass gold, String phrase, FailureClass pred,
                                List<String> excerpt, Boolean classOk, Boolean evidence) {
        SetAJob j = new SetAJob("o/r", run, "job-" + run, gold, phrase, List.of("l"));
        return new JobOutcome(j, new BaselineResult(pred, excerpt), classOk, evidence);
    }

    /** Hand-checked set: run r1 has two jobs (class right both, evidence hit/miss), r2 wrong, r3 UNKNOWN. */
    private static List<JobOutcome> sample() {
        return List.of(
                o("r1", FailureClass.STATIC_ANALYSIS, "p1", FailureClass.STATIC_ANALYSIS, List.of("x"), true, true),
                new JobOutcome(new SetAJob("o/r", "r1", "job-r1b", FailureClass.STATIC_ANALYSIS, "p2", List.of("l")),
                        new BaselineResult(FailureClass.STATIC_ANALYSIS, List.of("x")), true, false),
                o("r2", FailureClass.INFRA_NETWORK, "p3", FailureClass.UNKNOWN, List.of(), false, false),
                o("r3", FailureClass.UNKNOWN, null, FailureClass.UNKNOWN, List.of(), true, null));
    }

    @Test
    void headerAndClassSection() {
        String s = Report.format("B2", sample(), true, true);
        assertTrue(s.contains("jobs: 4, runs: 3"));
        assertTrue(s.contains("STATIC_ANALYSIS: recall 2/2 jobs, 1/1 runs; precision 2/2 jobs"));
        assertTrue(s.contains("INFRA_NETWORK: recall 0/1 jobs, 0/1 runs; precision n/a (never predicted)"));
        assertTrue(s.contains("UNKNOWN: recall 1/1 jobs, 1/1 runs; precision 1/2 jobs"));
        assertTrue(s.contains("class correct: 3 of 4 jobs, 2 of 3 runs"));
    }

    @Test
    void confusionMatrixRows() {
        String s = Report.format("B2", sample(), true, true);
        String fmt = "%-24s%22d%22d%22d";
        assertTrue(s.contains(String.format(Locale.ROOT, fmt, "STATIC_ANALYSIS", 2, 0, 0)));
        assertTrue(s.contains(String.format(Locale.ROOT, fmt, "INFRA_NETWORK", 0, 0, 1)));
        assertTrue(s.contains(String.format(Locale.ROOT, fmt, "UNKNOWN", 0, 0, 1)));
    }

    @Test
    void evidenceSection() {
        String s = Report.format("B2", sample(), true, true);
        assertTrue(s.contains("hit: 1 of 3 jobs, 0 of 2 runs"));
        assertTrue(s.contains("mean excerpt length: 0.67 lines"));
    }

    @Test
    void rightForTheRightReasonTable() {
        String s = Report.format("B2", sample(), true, true);
        assertTrue(s.contains("class correct, evidence hit (right for the right reason): jobs 1, runs 0"));
        assertTrue(s.contains("class correct, evidence miss (accidental): jobs 1, runs 0"));
        assertTrue(s.contains("class wrong, evidence hit: jobs 0, runs 0"));
        assertTrue(s.contains("class wrong, evidence miss: jobs 1, runs 1"));
        assertTrue(s.contains("runs with mixed cells: 1"));
    }

    @Test
    void neverPrintsAPercentage() {
        assertTrue(!Report.format("B2", sample(), true, true).contains("%"));
    }

    @Test
    void notBlindLineOnlyForB2() {
        assertTrue(Report.format("B2", sample(), true, true).contains("B2 is not blind"));
        assertTrue(!Report.format("B0", sample(), true, false).contains("not blind"));
    }

    @Test
    void evidenceOnlyReportHasNoClassSections() {
        List<JobOutcome> outs = List.of(
                o("r1", FailureClass.INFRA_NETWORK, "p", null, List.of("x"), null, true));
        String s = Report.format("B1", outs, false, true);
        assertTrue(s.contains("hit: 1 of 1 jobs, 1 of 1 runs"));
        assertTrue(!s.contains("-- class"));
        assertTrue(!s.contains("right for the right reason (jobs"));
    }

    @Test
    void classOnlyReportHasNoEvidenceSection() {
        String s = Report.format("B0", sample(), true, false);
        assertTrue(s.contains("-- class"));
        assertTrue(!s.contains("-- evidence-hit"));
    }

    @Test
    void classScoringNeedsAPredictedClass() {
        List<JobOutcome> outs = List.of(o("r1", FailureClass.INFRA_NETWORK, "p", null, List.of(), null, false));
        assertThrows(IllegalArgumentException.class, () -> Report.format("X", outs, true, false));
    }
}
