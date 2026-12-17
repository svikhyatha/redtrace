package io.github.svikhyatha.redtrace.analyzer.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import io.github.svikhyatha.redtrace.analyzer.baseline.KeywordBaseline;
import io.github.svikhyatha.redtrace.analyzer.baseline.KeywordRules;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class B2RobustnessTest {
    private static final Path KEYWORD_FILE = Path.of("..", "eval", "baselines", "b2-keywords.txt");

    private static SetAJob job(String run, FailureClass label, String... lines) {
        return new SetAJob("o/r", run, "job-" + run, label, label == FailureClass.UNKNOWN ? null : "p", List.of(lines));
    }

    private static List<B2Robustness.Detail> analyze(List<SetAJob> jobs) throws IOException {
        assertTrue(Files.exists(KEYWORD_FILE), "frozen keyword file not found: " + KEYWORD_FILE.toAbsolutePath());
        KeywordRules rules = KeywordRules.load(KEYWORD_FILE);
        return B2Robustness.analyze(new KeywordBaseline(rules), rules, jobs);
    }

    private static List<SetAJob> sampleJobs() {
        return List.of(
                job("1", FailureClass.STATIC_ANALYSIS, "[ERROR] Checkstyle violation", "[ERROR] COMPILATION ERROR"),
                job("2", FailureClass.INFRA_NETWORK, "java.net.SocketException: Connection reset"),
                job("3", FailureClass.UNKNOWN, "all good"),
                job("4", FailureClass.INFRA_NETWORK, "[ERROR] Checkstyle violation"));
    }

    @Test
    void twoCompetingClassesGiveHalfTheOrders() throws IOException {
        B2Robustness.Detail d = analyze(sampleJobs()).get(0);
        assertEquals(FailureClass.STATIC_ANALYSIS, d.official());
        assertEquals(2, d.matches().size());
        assertTrue(!d.unambiguous());
        assertEquals(60, d.correctOrders());
        assertEquals(120, d.totalOrders());
    }

    @Test
    void singleMatchIsUnambiguousAndRobust() throws IOException {
        B2Robustness.Detail d = analyze(sampleJobs()).get(1);
        assertTrue(d.unambiguous());
        assertEquals(FailureClass.INFRA_NETWORK, d.official());
        assertEquals(120, d.correctOrders());
    }

    @Test
    void noMatchIsUnknownInEveryOrder() throws IOException {
        B2Robustness.Detail d = analyze(sampleJobs()).get(2);
        assertEquals(FailureClass.UNKNOWN, d.official());
        assertTrue(d.matches().isEmpty());
        assertEquals(120, d.correctOrders());
    }

    @Test
    void wrongSingleMatchIsWrongInEveryOrder() throws IOException {
        assertEquals(0, analyze(sampleJobs()).get(3).correctOrders());
    }

    @Test
    void summaryCountsAndNoBestOrder() throws IOException {
        String s = B2Robustness.format(analyze(sampleJobs()));
        assertTrue(s.contains("jobs correct in all orders: 2, in no order: 1, in some orders: 1"));
        assertTrue(s.contains("correct in 60 of 120 orders"));
        assertTrue(s.contains("matched STATIC_ANALYSIS (1 lines), first: [ERROR] Checkstyle violation"));
        assertTrue(!s.contains("best"));
    }

    @Test
    void permutationsAreAll120AndStartWithInputOrder() {
        List<FailureClass> in = List.of(FailureClass.CONFIG_WORKFLOW, FailureClass.STATIC_ANALYSIS,
                FailureClass.DEPENDENCY_RESOLUTION, FailureClass.INFRA_NETWORK, FailureClass.CODE_REGRESSION);
        List<List<FailureClass>> p = B2Robustness.permutations(in);
        assertEquals(120, p.size());
        assertEquals(120, new HashSet<>(p).size());
        assertEquals(in, p.get(0));
    }
}
