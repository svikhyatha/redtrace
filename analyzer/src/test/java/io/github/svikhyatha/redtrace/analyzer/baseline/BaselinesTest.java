package io.github.svikhyatha.redtrace.analyzer.baseline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BaselinesTest {
    /** Surefire runs with the module folder as working directory, so the repo root is one up. */
    private static final Path KEYWORD_FILE = Path.of("..", "eval", "baselines", "b2-keywords.txt");

    private static KeywordBaseline b2() throws IOException {
        assertTrue(Files.exists(KEYWORD_FILE), "frozen keyword file not found: " + KEYWORD_FILE.toAbsolutePath());
        return new KeywordBaseline(KeywordRules.load(KEYWORD_FILE));
    }

    @Test
    void frozenFileHasExpectedShape() throws IOException {
        KeywordRules r = KeywordRules.load(KEYWORD_FILE);
        assertEquals(7, r.filters().size());
        assertEquals(List.of(FailureClass.CONFIG_WORKFLOW, FailureClass.STATIC_ANALYSIS,
                FailureClass.DEPENDENCY_RESOLUTION, FailureClass.INFRA_NETWORK,
                FailureClass.CODE_REGRESSION), r.priority());
        assertEquals(5, r.keywords(FailureClass.CONFIG_WORKFLOW).size());
        assertEquals(6, r.keywords(FailureClass.STATIC_ANALYSIS).size());
        assertEquals(6, r.keywords(FailureClass.DEPENDENCY_RESOLUTION).size());
        assertEquals(12, r.keywords(FailureClass.INFRA_NETWORK).size());
        assertEquals(8, r.keywords(FailureClass.CODE_REGRESSION).size());
        assertTrue(r.filters().contains("Error:"));
    }

    @Test
    void b0AlwaysUnknown() {
        BaselineResult r = new AlwaysUnknownBaseline().analyze(List.of("[ERROR] Checkstyle violation"));
        assertEquals(FailureClass.UNKNOWN, r.failureClass());
        assertTrue(r.excerpt().isEmpty());
    }

    @Test
    void b1TakesFirstErrorLineAndNoClass() {
        BaselineResult r = new FirstErrorLineBaseline()
                .analyze(List.of("start", "[ERROR] first", "[ERROR] second"));
        assertNull(r.failureClass());
        assertEquals(List.of("[ERROR] first"), r.excerpt());
    }

    @Test
    void b1IsCaseSensitiveAndEmptyWithoutMatch() {
        BaselineResult r = new FirstErrorLineBaseline().analyze(List.of("[error] x", "ERROR y"));
        assertNull(r.failureClass());
        assertTrue(r.excerpt().isEmpty());
    }

    @Test
    void b2StaticAnalysis() throws IOException {
        BaselineResult r = b2().analyze(List.of("noise", "[ERROR] You have 1 Checkstyle violation"));
        assertEquals(FailureClass.STATIC_ANALYSIS, r.failureClass());
        assertEquals(List.of("[ERROR] You have 1 Checkstyle violation"), r.excerpt());
    }

    @Test
    void b2Http429OnExceptionLine() throws IOException {
        String line = "java.io.IOException: Server returned HTTP response code: 429 for URL: x";
        BaselineResult r = b2().analyze(List.of(line));
        assertEquals(FailureClass.INFRA_NETWORK, r.failureClass());
        assertEquals(List.of(line), r.excerpt());
    }

    @Test
    void b2IgnoresKeywordOnLineWithoutFilterToken() throws IOException {
        BaselineResult r = b2().analyze(List.of("Too Many Requests"));
        assertEquals(FailureClass.UNKNOWN, r.failureClass());
        assertTrue(r.excerpt().isEmpty());
    }

    @Test
    void b2IsCaseSensitive() throws IOException {
        BaselineResult r = b2().analyze(List.of("[ERROR] checkstyle violation"));
        assertEquals(FailureClass.UNKNOWN, r.failureClass());
    }

    @Test
    void b2PriorityStaticBeatsInfraBeatsCode() throws IOException {
        String code = "[ERROR] COMPILATION ERROR";
        String infra = "java.net.SocketException: Connection reset";
        String stat = "[ERROR] Checkstyle violation";
        assertEquals(FailureClass.STATIC_ANALYSIS, b2().analyze(List.of(code, infra, stat)).failureClass());
        BaselineResult r = b2().analyze(List.of(code, infra));
        assertEquals(FailureClass.INFRA_NETWORK, r.failureClass());
        assertEquals(List.of(infra), r.excerpt());
    }

    @Test
    void b2FirstMatchingLineOfChosenClass() throws IOException {
        BaselineResult r = b2().analyze(List.of("[ERROR] Checkstyle violation a", "[ERROR] Checkstyle violation b"));
        assertEquals(List.of("[ERROR] Checkstyle violation a"), r.excerpt());
    }

    @Test
    void b2EtimedoutIsFilterAndKeyword() throws IOException {
        BaselineResult r = b2().analyze(List.of("npm ERR! ETIMEDOUT"));
        assertEquals(FailureClass.INFRA_NETWORK, r.failureClass());
    }

    @Test
    void b2NoMatchIsUnknownWithEmptyExcerpt() throws IOException {
        BaselineResult r = b2().analyze(List.of("all good", ""));
        assertEquals(FailureClass.UNKNOWN, r.failureClass());
        assertTrue(r.excerpt().isEmpty());
    }

    @Test
    void b2AllMatchesCountsLinesAndKeepsFirst() throws IOException {
        Map<FailureClass, KeywordBaseline.ClassMatch> m = b2().allMatches(List.of(
                "[ERROR] COMPILATION ERROR", "[ERROR] cannot find symbol",
                "java.net.SocketException: Connection reset"));
        assertEquals(2, m.size());
        assertEquals(2, m.get(FailureClass.CODE_REGRESSION).lines());
        assertEquals("[ERROR] COMPILATION ERROR", m.get(FailureClass.CODE_REGRESSION).firstLine());
        assertEquals(1, m.get(FailureClass.INFRA_NETWORK).lines());
    }

    @Test
    void rulesRejectBadInput() {
        List<String> ok = List.of("FILTER|ERROR", "PRIORITY|CODE_REGRESSION", "CODE_REGRESSION|x");
        KeywordRules.parse(ok);
        assertThrows(IllegalArgumentException.class, () -> KeywordRules.parse(
                List.of("FILTER|ERROR", "PRIORITY|CODE_REGRESSION", "CODE_REGRESSION|x", "BOGUS|y")));
        assertThrows(IllegalArgumentException.class, () -> KeywordRules.parse(
                List.of("FILTER|ERROR", "CODE_REGRESSION|x")));
        assertThrows(IllegalArgumentException.class, () -> KeywordRules.parse(
                List.of("PRIORITY|CODE_REGRESSION", "CODE_REGRESSION|x")));
        assertThrows(IllegalArgumentException.class, () -> KeywordRules.parse(
                List.of("FILTER|ERROR", "PRIORITY|CODE_REGRESSION,CODE_REGRESSION", "CODE_REGRESSION|x")));
        assertThrows(IllegalArgumentException.class, () -> KeywordRules.parse(
                List.of("FILTER|ERROR", "PRIORITY|CODE_REGRESSION", "CODE_REGRESSION|")));
        assertThrows(IllegalArgumentException.class, () -> KeywordRules.parse(
                List.of("FILTER|ERROR", "PRIORITY|CODE_REGRESSION,STATIC_ANALYSIS", "CODE_REGRESSION|x")));
    }
}
