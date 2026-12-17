package io.github.svikhyatha.redtrace.analyzer.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.baseline.BaselineResult;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.List;
import org.junit.jupiter.api.Test;

class GroupingCheckTest {
    private static JobOutcome o(String repo, String run, String phrase, String... excerpt) {
        FailureClass label = phrase == null ? FailureClass.UNKNOWN : FailureClass.INFRA_NETWORK;
        SetAJob j = new SetAJob(repo, run, "job-" + run, label, phrase, List.of("l"));
        return new JobOutcome(j, new BaselineResult(label, List.of(excerpt)), true, phrase == null ? null : true);
    }

    @Test
    void sameCauseWithOnlyVolatileDifferencesIsOneGroup() {
        GroupingCheck.Result r = GroupingCheck.analyze(List.of(
                o("a/x", "1", "ETIMEDOUT", "12:00:01 error code: 'ETIMEDOUT'"),
                o("a/x", "2", "ETIMEDOUT", "13:59:59 error code: 'ETIMEDOUT'")));
        assertEquals(1, r.groups().size());
        assertEquals(1, r.sameCausePairs());
        assertEquals(0, r.falseSplits());
        assertEquals(0, r.differentCausePairs());
    }

    @Test
    void sameCauseWithDifferentTextIsAFalseSplit() {
        GroupingCheck.Result r = GroupingCheck.analyze(List.of(
                o("a/x", "1", "ETIMEDOUT", "Foo.java:[17] ETIMEDOUT"),
                o("a/x", "2", "ETIMEDOUT", "Foo.java:[18] ETIMEDOUT")));
        assertEquals(2, r.groups().size());
        assertEquals(1, r.sameCausePairs());
        assertEquals(1, r.falseSplits());
    }

    @Test
    void differentCauseWithIdenticalTextIsAFalseMerge() {
        GroupingCheck.Result r = GroupingCheck.analyze(List.of(
                o("a/x", "1", "Checkstyle violation", "[ERROR] You have 1 Checkstyle violation"),
                o("b/y", "2", "Checkstyle violation", "[ERROR] You have 1 Checkstyle violation")));
        assertEquals(1, r.groups().size());
        assertEquals(1, r.differentCausePairs());
        assertEquals(1, r.falseMerges());
        assertEquals(0, r.sameCausePairs());
    }

    @Test
    void differentCauseAndDifferentTextStaysApart() {
        GroupingCheck.Result r = GroupingCheck.analyze(List.of(
                o("a/x", "1", "429", "HTTP response code: 429"),
                o("a/x", "2", "503", "HTTP response code: 503")));
        assertEquals(2, r.groups().size());
        assertEquals(1, r.differentCausePairs());
        assertEquals(0, r.falseMerges());
    }

    @Test
    void unknownJobsAndJobsWithoutEvidenceAreExcluded() {
        GroupingCheck.Result r = GroupingCheck.analyze(List.of(
                o("a/x", "1", null),
                o("a/x", "2", "ETIMEDOUT"),
                o("a/x", "3", "ETIMEDOUT", "error ETIMEDOUT")));
        assertEquals(2, r.scoredJobs());
        assertEquals(1, r.withFingerprint());
        assertEquals(0, r.sameCausePairs());
        assertEquals(0, r.differentCausePairs());
    }

    @Test
    void sixJobsPairCounts() {
        GroupingCheck.Result r = GroupingCheck.analyze(List.of(
                o("a/x", "1", "p", "same line"),
                o("a/x", "2", "p", "same line"),
                o("a/x", "3", "p", "same line"),
                o("b/y", "4", "q", "other line"),
                o("b/y", "5", "q", "other line"),
                o("c/z", "6", "r", "third line")));
        assertEquals(4, r.sameCausePairs());
        assertEquals(11, r.differentCausePairs());
        assertEquals(0, r.falseSplits());
        assertEquals(0, r.falseMerges());
        assertEquals(3, r.groups().size());
    }

    @Test
    void formatShowsCountsAndNoPercent() {
        String s = GroupingCheck.format(GroupingCheck.analyze(List.of(
                o("a/x", "1", "p", "same line"), o("a/x", "2", "p", "same line"))));
        assertTrue(s.contains("scored jobs with a fingerprint: 2 of 2"));
        assertTrue(s.contains("fingerprint groups: 1"));
        assertTrue(s.contains("same-cause pairs: 1, false splits: 0"));
        assertTrue(s.contains("different-cause pairs: 0, false merges: 0"));
        assertTrue(s.contains("1 / job-1; 2 / job-2"));
        assertTrue(!s.contains("%"));
    }
}
