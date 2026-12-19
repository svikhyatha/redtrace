package io.github.svikhyatha.redtrace.analyzer.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SetBLoaderTest {
    private static final String TS = "2026-12-19T18:20:46.8148374Z ";
    private static final String LOG = TS + "redtrace-setb case=case/k01\n" + TS + "[ERROR] boom cannot be converted to int\n";

    private static byte[] zip(String entry, byte[] data) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            z.putNextEntry(new ZipEntry(entry));
            z.write(data);
            z.closeEntry();
        }
        return bos.toByteArray();
    }

    private static void writeLog(Path data, String id, byte[] log, String entry, String occurrences,
                                 StringBuilder index, String shaOverride) throws IOException {
        Files.createDirectories(data.resolve("fixtures"));
        byte[] z = zip(entry, log);
        Files.write(data.resolve("fixtures").resolve(id + ".zip"), z);
        String sha = shaOverride != null ? shaOverride : SetALoader.sha256(z);
        index.append('"').append(id).append("\",\"").append(sha).append("\",\"0_build.txt\",\"").append(occurrences).append("\"\n");
    }

    private static final String MANIFEST_HEAD = "case_id,split,class,cause_id,role,fault_label,gold_phrase\n";
    private static final String INDEX_HEAD = "\"case_id\",\"source_sha256\",\"entry\",\"occurrences\"\n";

    @Test
    void loadsOnlyTheRequestedSplitAndNeverOpensTheOther(@TempDir Path dir) throws IOException {
        Path set = dir.resolve("set");
        Path data = dir.resolve("data");
        Files.createDirectories(set);
        Files.writeString(set.resolve("manifest.csv"), MANIFEST_HEAD
                + "k01,dev,CODE_REGRESSION,code-types,first,x,cannot be converted to int\n"
                + "k02,heldout,CODE_REGRESSION,code-symbol,first,x,getOrDefualt\n");
        StringBuilder idx = new StringBuilder(INDEX_HEAD);
        writeLog(data, "k01", LOG.getBytes(StandardCharsets.UTF_8), "0_build.txt", "1", idx, null);
        // k02 has no log and no index row at all: a dev load must not care
        Files.writeString(data.resolve("fixtures-index.csv"), idx.toString());
        List<SetAJob> jobs = SetBLoader.load(set, data, "dev");
        assertEquals(1, jobs.size());
        SetAJob j = jobs.get(0);
        assertEquals("redtrace-setb", j.repo());
        assertEquals("k01", j.runId());
        assertEquals("build", j.jobName());
        assertEquals(FailureClass.CODE_REGRESSION, j.label());
        assertEquals("cannot be converted to int", j.phrase());
        assertTrue(j.cleanedLines().contains("[ERROR] boom cannot be converted to int"));
        assertThrows(IllegalArgumentException.class, () -> SetBLoader.load(set, data, "heldout"));
    }

    private static Path[] setup(Path dir, String manifestRow, byte[] log, String occurrences, String sha,
                                String entry) throws IOException {
        Path set = dir.resolve("set");
        Path data = dir.resolve("data");
        Files.createDirectories(set);
        Files.writeString(set.resolve("manifest.csv"), MANIFEST_HEAD + manifestRow);
        StringBuilder idx = new StringBuilder(INDEX_HEAD);
        writeLog(data, "k01", log, entry, occurrences, idx, sha);
        Files.writeString(data.resolve("fixtures-index.csv"), idx.toString());
        return new Path[] {set, data};
    }

    private static final String ROW = "k01,dev,CODE_REGRESSION,code-types,first,x,cannot be converted to int\n";

    @Test
    void goodSetupLoads(@TempDir Path dir) throws IOException {
        Path[] p = setup(dir, ROW, LOG.getBytes(StandardCharsets.UTF_8), "1", null, "0_build.txt");
        assertEquals(1, SetBLoader.load(p[0], p[1], "dev").size());
    }

    @Test
    void shaMismatchFails(@TempDir Path dir) throws IOException {
        Path[] p = setup(dir, ROW, LOG.getBytes(StandardCharsets.UTF_8), "1", "00".repeat(32), "0_build.txt");
        assertThrows(IllegalArgumentException.class, () -> SetBLoader.load(p[0], p[1], "dev"));
    }

    @Test
    void missingZipEntryFails(@TempDir Path dir) throws IOException {
        Path[] p = setup(dir, ROW, LOG.getBytes(StandardCharsets.UTF_8), "1", null, "other.txt");
        assertThrows(IllegalArgumentException.class, () -> SetBLoader.load(p[0], p[1], "dev"));
    }

    @Test
    void phraseNotInLogFails(@TempDir Path dir) throws IOException {
        Path[] p = setup(dir, "k01,dev,CODE_REGRESSION,c,first,x,never there\n",
                LOG.getBytes(StandardCharsets.UTF_8), "1", null, "0_build.txt");
        assertThrows(IllegalArgumentException.class, () -> SetBLoader.load(p[0], p[1], "dev"));
    }

    @Test
    void phraseInTooManyLinesFails(@TempDir Path dir) throws IOException {
        String log = (TS + "x phrase\n").repeat(6);
        Path[] p = setup(dir, "k01,dev,CODE_REGRESSION,c,first,x,phrase\n",
                log.getBytes(StandardCharsets.UTF_8), "6", null, "0_build.txt");
        assertThrows(IllegalArgumentException.class, () -> SetBLoader.load(p[0], p[1], "dev"));
    }

    @Test
    void occurrenceCountDifferentFromIndexFails(@TempDir Path dir) throws IOException {
        Path[] p = setup(dir, ROW, LOG.getBytes(StandardCharsets.UTF_8), "2", null, "0_build.txt");
        assertThrows(IllegalArgumentException.class, () -> SetBLoader.load(p[0], p[1], "dev"));
    }

    @Test
    void invalidUtf8Fails(@TempDir Path dir) throws IOException {
        byte[] bad = {(byte) 0xC3, (byte) 0x28, '\n'};
        Path[] p = setup(dir, ROW, bad, "1", null, "0_build.txt");
        assertThrows(IOException.class, () -> SetBLoader.load(p[0], p[1], "dev"));
    }

    @Test
    void unknownClassAndUnknownSplitFail(@TempDir Path dir) throws IOException {
        Path[] a = setup(dir.resolve("a"), "k01,dev,NOT_A_CLASS,c,first,x,cannot be converted to int\n",
                LOG.getBytes(StandardCharsets.UTF_8), "1", null, "0_build.txt");
        assertThrows(IllegalArgumentException.class, () -> SetBLoader.load(a[0], a[1], "dev"));
        Path[] b = setup(dir.resolve("b"), "k01,test,CODE_REGRESSION,c,first,x,cannot be converted to int\n",
                LOG.getBytes(StandardCharsets.UTF_8), "1", null, "0_build.txt");
        assertThrows(IllegalArgumentException.class, () -> SetBLoader.load(b[0], b[1], "dev"));
        assertThrows(IllegalArgumentException.class, () -> SetBLoader.load(b[0], b[1], "all"));
    }

    @Test
    void missingIndexRowAndDuplicateManifestRowFail(@TempDir Path dir) throws IOException {
        Path[] a = setup(dir.resolve("a"), ROW.replace("k01", "k07"),
                LOG.getBytes(StandardCharsets.UTF_8), "1", null, "0_build.txt");
        assertThrows(IllegalArgumentException.class, () -> SetBLoader.load(a[0], a[1], "dev"));
        Path[] b = setup(dir.resolve("b"), ROW + ROW, LOG.getBytes(StandardCharsets.UTF_8), "1", null, "0_build.txt");
        assertThrows(IllegalArgumentException.class, () -> SetBLoader.load(b[0], b[1], "dev"));
    }

    @Test
    void realManifestParsesAndHasTheDesignedShape() throws IOException {
        List<java.util.Map<String, String>> rows = CsvParser.read(Path.of("..", "eval", "set-b", "manifest.csv"));
        assertEquals(30, rows.size());
        long dev = rows.stream().filter(r -> r.get("split").equals("dev")).count();
        assertEquals(15L, dev);
        for (FailureClass c : FailureClass.values()) {
            if (c == FailureClass.UNKNOWN) {
                continue;
            }
            for (String s : new String[] {"dev", "heldout"}) {
                long n = rows.stream().filter(r -> r.get("class").equals(c.name()) && r.get("split").equals(s)).count();
                assertEquals(3, n, c + " " + s);
            }
        }
        // a fault never appears in both splits
        for (java.util.Map<String, String> a : rows) {
            for (java.util.Map<String, String> b : rows) {
                if (a.get("cause_id").equals(b.get("cause_id"))) {
                    assertEquals(a.get("split"), b.get("split"), a.get("cause_id"));
                }
            }
        }
    }
}
