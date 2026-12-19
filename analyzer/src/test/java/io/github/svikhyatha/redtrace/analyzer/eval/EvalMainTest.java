package io.github.svikhyatha.redtrace.analyzer.eval;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import io.github.svikhyatha.redtrace.analyzer.baseline.KeywordRules;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class EvalMainTest {
    @Test
    void renderContainsAllFourSectionsAndTheCaveat() throws IOException {
        KeywordRules rules = KeywordRules.load(Path.of("..", "eval", "baselines", "b2-keywords.txt"));
        List<SetAJob> jobs = List.of(
                new SetAJob("o/r", "1", "j1", FailureClass.STATIC_ANALYSIS, "Checkstyle violation",
                        List.of("[INFO] start", "[ERROR] You have 1 Checkstyle violation")),
                new SetAJob("o/r", "2", "j2", FailureClass.UNKNOWN, null, List.of("[INFO] odd")));
        String s = EvalMain.render(jobs, rules);
        assertTrue(s.contains("=== B0 on Set A"));
        assertTrue(s.contains("=== B1 on Set A"));
        assertTrue(s.contains("=== B2 on Set A"));
        assertTrue(s.contains("=== B2 competing matches and priority robustness"));
        assertTrue(s.contains("B2 is not blind"));
        assertTrue(s.contains("=== B2 excerpt fingerprints on Set A"));
        assertTrue(s.contains("false merges: 0"));
        assertTrue(s.contains("=== A0 on Set A"));
        assertTrue(s.contains("=== A0 excerpt fingerprints on Set A"));
        assertTrue(s.contains("=== A1 on Set A"));
        assertTrue(s.contains("=== A1 excerpt fingerprints on Set A"));
        assertTrue(s.contains("A0 draft rules are frozen"));
        assertTrue(s.contains("hit: 1 of 1 jobs, 1 of 1 runs"));
        assertTrue(!s.contains("%"));
    }
}
