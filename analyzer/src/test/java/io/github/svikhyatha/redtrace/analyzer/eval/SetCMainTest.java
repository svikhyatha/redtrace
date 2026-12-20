package io.github.svikhyatha.redtrace.analyzer.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Made-up logs only. */
class SetCMainTest {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(Object... args) throws IOException {
        out.reset();
        err.reset();
        return SetCMain.run(Arrays.stream(args).map(Object::toString).toArray(String[]::new),
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    private static void data(Path dir) throws IOException {
        StringBuilder index = new StringBuilder("case_id,source_sha256,entry,occurrences\n");
        for (String id : new String[] {"k01", "k02"}) {
            Path zip = Files.createDirectories(dir.resolve("fixtures")).resolve(id + ".zip");
            try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(zip))) {
                z.putNextEntry(new ZipEntry("log.txt"));
                z.write("curl: (6) Could not resolve host: x\n##[error]Process completed with exit code 6.\n"
                        .getBytes(StandardCharsets.UTF_8));
            }
            index.append(id).append(',').append(SetALoader.sha256(Files.readAllBytes(zip))).append(",log.txt,1\n");
        }
        Files.writeString(dir.resolve("fixtures-index.csv"), index);
        Files.writeString(dir.resolve("manifest.csv"), "case_id,split,class,gold_phrase\n"
                + "k01,dev,INFRA_NETWORK,resolve host\nk02,heldout,INFRA_NETWORK,resolve host\n");
    }

    @Test
    void devScoresOnlyA2OnBothOldSplits(@TempDir Path dir) throws Exception {
        data(dir);
        assertEquals(0, run("dev", dir, dir));
        String s = out.toString(StandardCharsets.UTF_8);
        assertTrue(s.contains("=== A2 on Set B (all 30 jobs) (development set;"), s);
        assertTrue(s.contains("jobs: 2, runs: 2"));
        assertTrue(s.contains("a fit, not a result"));
        assertFalse(s.contains("=== A1"));
        assertFalse(s.contains("%"));
    }

    @Test
    void heldOutNeedsFrozenRulesAndRunsOnce(@TempDir Path dir) throws Exception {
        data(dir);
        Path report = dir.resolve("report.txt");
        Object[] args = {"heldout", dir, dir, Path.of("..", "eval", "baselines", "b2-keywords.txt"), report};
        assertEquals(2, run(args));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("after the rules are frozen"));
        assertFalse(Files.exists(report));

        Files.writeString(dir.resolve("rules-frozen.txt"), "commit abc\n");
        assertEquals(0, run(args));
        String s = Files.readString(report);
        for (String n : new String[] {"B0", "B1", "B2", "A0", "A1", "A2"}) {
            assertTrue(s.contains("=== " + n + " on Set C held-out (held-out set;"), n);
        }
        assertFalse(s.contains("development set"), s);
        assertFalse(s.contains("Set B held-out"), s);
        assertFalse(out.toString(StandardCharsets.UTF_8).contains("recall"), "results go to the file only");

        assertEquals(2, run(args));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("only once"));
    }

    @Test
    void badUsageIsRefused() throws IOException {
        assertEquals(2, run("heldout", "a"));
        assertTrue(err.toString(StandardCharsets.UTF_8).contains("usage"));
    }
}
