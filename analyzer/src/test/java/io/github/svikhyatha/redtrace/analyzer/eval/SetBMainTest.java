package io.github.svikhyatha.redtrace.analyzer.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import io.github.svikhyatha.redtrace.analyzer.baseline.KeywordRules;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
        String s = SetBMain.render(SetBMain.DATASET, jobs, rules);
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

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(Object... args) throws IOException {
        out.reset();
        err.reset();
        return SetBMain.run(Arrays.stream(args).map(Object::toString).toArray(String[]::new),
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    @Test
    void badUsageIsRefused() throws IOException {
        assertEquals(2, run("a"));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("usage"));
        assertEquals(2, run("a", "b", "c", "heldout"));
        assertEquals(2, run("a", "b", "c", "all", "report.txt"));
        assertEquals(0, out.size());
    }

    /** Made-up logs only. The real held-out logs are never used in a test. */
    @Test
    void heldOutNeedsFrozenRulesAndRunsOnce(@TempDir Path dir) throws Exception {
        Path report = dir.resolve("report.txt");
        Object[] args = {dir, dir, Path.of("..", "eval", "baselines", "b2-keywords.txt"), "heldout", report};
        byte[] log = "curl: (22) The requested URL returned error: 503\n##[error]Process completed with exit code 22.\n"
                .getBytes(StandardCharsets.UTF_8);
        Path zip = Files.createDirectories(dir.resolve("fixtures")).resolve("k02.zip");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(zip))) {
            z.putNextEntry(new ZipEntry("log.txt"));
            z.write(log);
        }
        // k01 is a dev case without a log: the held-out run must not touch it.
        Files.writeString(dir.resolve("manifest.csv"), "case_id,split,class,gold_phrase\n"
                + "k01,dev,INFRA_NETWORK,x\nk02,heldout,INFRA_NETWORK,returned error: 503\n");
        Path index = dir.resolve("fixtures-index.csv");
        Files.writeString(index, "case_id,source_sha256,entry,occurrences\nk02,wrong,log.txt,1\n");

        assertEquals(2, run(args));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("after the rules are frozen"));

        Files.writeString(dir.resolve("rules-frozen.txt"), "commit abc\n");
        assertThrows(IllegalArgumentException.class, () -> run(args));
        assertFalse(Files.exists(report), "a failed run must leave no report");

        Files.writeString(index, "case_id,source_sha256,entry,occurrences\nk02,"
                + SetALoader.sha256(Files.readAllBytes(zip)) + ",log.txt,1\n");
        assertEquals(0, run(args));
        String s = Files.readString(report);
        assertTrue(s.startsWith("Rules frozen: commit abc\n"));
        for (String n : new String[] {"B0", "B1", "B2", "A0", "A1"}) {
            assertTrue(s.contains("=== " + n + " on Set B held-out (held-out set;"), n);
        }
        assertTrue(s.contains("jobs: 1, runs: 1"));
        assertTrue(s.contains("frozen before this run"));
        assertFalse(s.contains("development set"), s);
        assertFalse(s.contains("no longer blind"));
        assertFalse(s.contains("%"));
        assertFalse(out.toString(StandardCharsets.UTF_8).contains("recall"), "results go to the file only");

        assertEquals(2, run(args));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("only once"));
        assertEquals(s, Files.readString(report));
    }
}
