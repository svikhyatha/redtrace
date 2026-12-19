package io.github.svikhyatha.redtrace.analyzer.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import io.github.svikhyatha.redtrace.analyzer.baseline.KeywordRules;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class SetBMainTest {
    @Test
    void renderUsesTheSetBLabelAndNeverSetA() throws IOException {
        KeywordRules rules = KeywordRules.load(Path.of("..", "eval", "baselines", "b2-keywords.txt"));
        List<SetAJob> jobs = List.of(
                new SetAJob("redtrace-setb", "k01", "build", FailureClass.STATIC_ANALYSIS, "Unused import",
                        List.of("[INFO] start", "[WARN] x Unused import - java.util.List",
                                "[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.4.0:check")),
                new SetAJob("redtrace-setb", "k02", "build", FailureClass.STATIC_ANALYSIS, "Unused import",
                        List.of("[INFO] start", "[WARN] x Unused import - java.util.List",
                                "[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.4.0:check")));
        String s = SetBMain.render(jobs, rules);
        for (String n : new String[] {"B0", "B1", "B2", "A0", "A1"}) {
            assertTrue(s.contains("=== " + n + " on Set B dev"), n);
        }
        assertTrue(s.contains("=== B2 excerpt fingerprints on Set B dev"));
        assertTrue(s.contains("=== A0 excerpt fingerprints on Set B dev"));
        assertTrue(s.contains("=== A1 excerpt fingerprints on Set B dev"));
        assertTrue(s.contains("no longer blind to A1"));
        assertTrue(s.contains("=== B2 competing matches and priority robustness"));
        assertTrue(!s.contains("Set A"));
        assertTrue(!s.contains("%"));
        assertTrue(s.contains("jobs: 2, runs: 2"));
        assertTrue(s.contains("A0 draft rules are frozen"));
        assertTrue(s.contains("same author"));
    }

    @Test
    void heldOutAndBadUsageAreRefused() throws IOException {
        ByteArrayOutputStream e1 = new ByteArrayOutputStream();
        ByteArrayOutputStream o1 = new ByteArrayOutputStream();
        int c1 = SetBMain.run(new String[] {"a", "b", "c", "heldout"},
                new PrintStream(o1, true, StandardCharsets.UTF_8), new PrintStream(e1, true, StandardCharsets.UTF_8));
        assertEquals(2, c1);
        assertTrue(e1.toString(StandardCharsets.UTF_8).contains("held-out"));
        assertEquals(0, o1.size());
        ByteArrayOutputStream e2 = new ByteArrayOutputStream();
        int c2 = SetBMain.run(new String[] {"a"}, new PrintStream(new ByteArrayOutputStream()),
                new PrintStream(e2, true, StandardCharsets.UTF_8));
        assertEquals(2, c2);
        assertTrue(e2.toString(StandardCharsets.UTF_8).contains("usage"));
    }
}
