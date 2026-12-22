package io.github.svikhyatha.redtrace.analyses;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs the real SQL against PostgreSQL. Skipped unless REDTRACE_DB_TEST=true, so a plain test run
 * needs no database. Flyway creates the table if it is missing; the test rows are rolled back.
 * The table may already hold other rows, so the tests only look at their own.
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "REDTRACE_DB_TEST", matches = "true")
class JdbcAnalysisStoreTest {
    private static final String RUN = "https://github.com/a/b/actions/runs/123";

    @Autowired
    private AnalysisStore store;

    private AnalysisResponse save(String fingerprint, String evidence) {
        return save(fingerprint, evidence, null);
    }

    private AnalysisResponse save(String fingerprint, String evidence, String runUrl) {
        return store.save(new AnalysisResult(FailureClass.INFRA_NETWORK, List.of(), List.of(evidence),
                Optional.ofNullable(fingerprint), null), runUrl);
    }

    @Test
    void allFieldsAreStoredAndReadBack() {
        AnalysisResponse saved = store.save(new AnalysisResult(FailureClass.CODE_REGRESSION,
                List.of(FailureClass.INFRA_NETWORK), List.of("a \"quoted\", {line}", "\u2717 failed \u65e5\u672c"),
                Optional.of("abc"), "Run x"), RUN);
        assertNotNull(saved.createdAt());
        AnalysisResponse expected = new AnalysisResponse(saved.id(), saved.createdAt(), "CODE_REGRESSION",
                List.of("INFRA_NETWORK"), List.of("a \"quoted\", {line}", "\u2717 failed \u65e5\u672c"), "abc",
                "Run x", RUN);
        assertEquals(expected, saved);
        assertEquals(expected, store.findById(saved.id()).orElseThrow());
    }

    @Test
    void missingFingerprintAndStepAreReadBackAsNull() {
        long id = store.save(
                new AnalysisResult(FailureClass.UNKNOWN, List.of(), List.of(), Optional.empty(), null), null).id();
        AnalysisResponse r = store.findById(id).orElseThrow();
        assertNull(r.fingerprint());
        assertNull(r.failingStep());
        assertNull(r.runUrl());
        assertEquals(List.of(), r.evidence());
    }

    @Test
    void unknownIdIsEmpty() {
        assertTrue(store.findById(-1).isEmpty());
    }

    @Test
    void recentIsNewestFirst() {
        AnalysisResponse first = save(null, "one");
        AnalysisResponse second = save(null, "two");
        assertEquals(List.of(second, first), store.findRecent().subList(0, 2));
    }

    @Test
    void groupsCountEachFingerprintAndShowTheNewestAnalysis() {
        String big = UUID.randomUUID().toString();
        String small = UUID.randomUUID().toString();
        save(big, "old");
        AnalysisResponse newest = save(big, "new");
        save(small, "other");
        save(null, "no fingerprint");
        List<GroupResponse> all = store.findGroups();
        assertTrue(all.stream().noneMatch(g -> g.fingerprint() == null));
        List<GroupResponse> mine = all.stream()
                .filter(g -> g.fingerprint().equals(big) || g.fingerprint().equals(small)).toList();
        assertEquals(List.of(big, small), mine.stream().map(GroupResponse::fingerprint).toList());
        assertEquals(new GroupResponse(big, 2, newest.createdAt(), newest.createdAt(), newest.id(),
                "INFRA_NETWORK", List.of("new")), mine.get(0));
        assertEquals(1, mine.get(1).count());
    }

    @Test
    void oneRunCountsOnceAndAnalysesWithoutARunCountEach() {
        String print = UUID.randomUUID().toString();
        save(print, "x", RUN);
        save(print, "x", RUN);
        assertEquals(1, count(print));
        save(print, "x", RUN + "4");
        assertEquals(2, count(print));
        save(print, "x");
        save(print, "x");
        assertEquals(4, count(print));
    }

    private long count(String fingerprint) {
        return store.findGroups().stream().filter(g -> g.fingerprint().equals(fingerprint)).findFirst().orElseThrow().count();
    }

    @Test
    void aGitHubJobIsStoredOnceAndPastedLogsNeverClash() {
        long job = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000_000L) + 1;
        AnalysisResult r = new AnalysisResult(FailureClass.INFRA_NETWORK, List.of(), List.of("x"),
                Optional.of("gh-" + job), "Run x");
        assertTrue(store.findGitHubJob(job).isEmpty());
        Optional<AnalysisResponse> first = store.saveGitHubJob(r, RUN, "octo-org/example", job);
        assertTrue(first.isPresent());
        assertEquals(RUN, first.get().runUrl());
        assertEquals(first.get(), store.findGitHubJob(job).orElseThrow());
        assertTrue(store.saveGitHubJob(r, RUN, "octo-org/example", job).isEmpty());
        assertTrue(store.saveGitHubJob(r, RUN, "octo-org/example", job + 1).isPresent());
        // Pasted logs have no job id, and any number of them can be stored.
        save("p-" + job, "y");
        save("p-" + job, "y");
        assertEquals(2, store.findRecent().stream().filter(a -> ("p-" + job).equals(a.fingerprint())).count());
    }
}
