package io.github.svikhyatha.redtrace.analyzer.eval;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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

class SetALoaderTest {
    private static final String TS1 = "2026-01-01T00:00:00.1234567Z ";
    private static final String TS2 = "2026-01-01T00:00:01.0000000Z ";
    private static final String GOOD_LOG = TS1 + "[INFO] start\n" + TS2 + "[ERROR] You have 1 Checkstyle violation\n";

    /** One synthetic Set A job. Fields are public so each test can break exactly one thing. */
    static final class C {
        String repo = "o/r";
        String runId = "1";
        String job = "mvn (jdk, 25, x)";
        String label = "STATIC_ANALYSIS";
        String goldLabel = "STATIC_ANALYSIS";
        byte[] log = GOOD_LOG.getBytes(StandardCharsets.UTF_8);
        String sourceFile = "1-logs.zip";
        String entry = "0_mvn (jdk, 25, x).txt";
        String manifestEntry = entry;
        Long entryBytes = null;
        String sha = null;
        String scored = "yes";
        String phrase = "You have 1 Checkstyle violation";
        String occurrences = "1";
        String valid = "yes";
        boolean skipGold = false;
        boolean extraGold = false;
    }

    private static String sha(byte[] b) {
        return SetALoader.sha256(b);
    }

    private static byte[] zip(String entry, byte[] data) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bos)) {
            z.putNextEntry(new ZipEntry(entry));
            z.write(data);
            z.closeEntry();
        }
        return bos.toByteArray();
    }

    private static String q(String s) {
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }

    private static String row(String... f) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < f.length; i++) {
            sb.append(i == 0 ? "" : ",").append(q(f[i]));
        }
        return sb.append("\n").toString();
    }

    /** Writes fixtures/ and set-a/ under tmp, returns tmp. */
    private static void build(Path tmp, C c) throws IOException {
        Path fix = Files.createDirectories(tmp.resolve("fix"));
        Path setA = Files.createDirectories(tmp.resolve("seta"));
        byte[] source = c.sourceFile.endsWith(".zip") ? zip(c.entry, c.log) : c.log;
        if (!c.sourceFile.contains("/")) {
            Files.write(fix.resolve(c.sourceFile), source);
        }
        long eb = c.entryBytes != null ? c.entryBytes : c.log.length;
        String sh = c.sha != null ? c.sha : sha(source);
        String manifest = row("repo", "run_id", "job_name", "label", "source_file", "entry", "entry_bytes", "source_sha256")
                + row(c.repo, c.runId, c.job, c.label, c.sourceFile, c.manifestEntry, Long.toString(eb), sh);
        String gold = row("run_id", "job_name", "label", "phrase", "why", "match_mode", "scored_for_evidence", "occurrences", "valid");
        if (!c.skipGold) {
            gold += row(c.runId, c.job, c.goldLabel, c.phrase, "because, \"x\"", "exact_after_cleanup", c.scored, c.occurrences, c.valid);
        }
        if (c.extraGold) {
            gold += row("2", "other", "UNKNOWN", "", "n/a", "exact_after_cleanup", "no", "-1", "n/a");
        }
        Files.writeString(setA.resolve("manifest.csv"), manifest, StandardCharsets.UTF_8);
        Files.writeString(setA.resolve("evidence-gold.csv"), gold, StandardCharsets.UTF_8);
    }

    private static List<SetAJob> load(Path tmp) throws IOException {
        return SetALoader.load(tmp.resolve("seta"), tmp.resolve("fix"));
    }

    private static void expectFail(Path tmp, C c, Class<? extends Throwable> type, String fragment) throws IOException {
        build(tmp, c);
        Throwable t = assertThrows(type, () -> load(tmp));
        assertTrue(t.getMessage().contains(fragment), "message was: " + t.getMessage());
    }

    @Test
    void happyPathZip(@TempDir Path tmp) throws IOException {
        build(tmp, new C());
        List<SetAJob> jobs = load(tmp);
        assertEquals(1, jobs.size());
        SetAJob j = jobs.get(0);
        assertEquals("o/r", j.repo());
        assertEquals("1", j.runId());
        assertEquals("mvn (jdk, 25, x)", j.jobName());
        assertEquals(FailureClass.STATIC_ANALYSIS, j.label());
        assertEquals("You have 1 Checkstyle violation", j.phrase());
        assertEquals(List.of("[INFO] start", "[ERROR] You have 1 Checkstyle violation", ""), j.cleanedLines());
    }

    @Test
    void plainTxtSourceIsTheLog(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.sourceFile = "9-x.txt";
        c.manifestEntry = "ignored";
        build(tmp, c);
        assertEquals("[INFO] start", load(tmp).get(0).cleanedLines().get(0));
    }

    @Test
    void unknownJobHasNoPhrase(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.label = "UNKNOWN";
        c.goldLabel = "UNKNOWN";
        c.scored = "no";
        c.phrase = "";
        c.occurrences = "-1";
        c.valid = "n/a";
        build(tmp, c);
        SetAJob j = load(tmp).get(0);
        assertEquals(FailureClass.UNKNOWN, j.label());
        assertNull(j.phrase());
    }

    @Test
    void bomIsStrippedSoFirstLineTimestampIsCleaned(@TempDir Path tmp) throws IOException {
        C c = new C();
        byte[] body = GOOD_LOG.getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[body.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(body, 0, withBom, 3, body.length);
        c.log = withBom;
        build(tmp, c);
        assertEquals("[INFO] start", load(tmp).get(0).cleanedLines().get(0));
    }

    @Test
    void hashMismatchFails(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.sha = "0".repeat(64);
        expectFail(tmp, c, IllegalArgumentException.class, "sha256 mismatch");
    }

    @Test
    void entryBytesMismatchFails(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.entryBytes = 5L;
        expectFail(tmp, c, IllegalArgumentException.class, "entry_bytes mismatch");
    }

    @Test
    void missingZipEntryFails(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.manifestEntry = "nope.txt";
        expectFail(tmp, c, IllegalArgumentException.class, "zip entry not found");
    }

    @Test
    void sourceFileMustBePlainName(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.sourceFile = "sub/1-logs.zip";
        expectFail(tmp, c, IllegalArgumentException.class, "plain file name");
    }

    @Test
    void missingSourceFileFails(@TempDir Path tmp) throws IOException {
        build(tmp, new C());
        Files.delete(tmp.resolve("fix").resolve("1-logs.zip"));
        Throwable t = assertThrows(IllegalArgumentException.class, () -> load(tmp));
        assertTrue(t.getMessage().contains("source file not found"));
    }

    @Test
    void invalidUtf8Fails(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.log = new byte[] {'a', (byte) 0xFF, '\n'};
        c.phrase = "a";
        expectFail(tmp, c, IOException.class, "not valid UTF-8");
    }

    @Test
    void occurrencesMustMatchFile(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.occurrences = "2";
        expectFail(tmp, c, IllegalArgumentException.class, "file says 2");
    }

    @Test
    void phraseMissingFromLogFails(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.phrase = "not in this log";
        expectFail(tmp, c, IllegalArgumentException.class, "must be 1 to 5");
    }

    @Test
    void phraseInMoreThanFiveLinesFails(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.log = ("hit\n".repeat(6)).getBytes(StandardCharsets.UTF_8);
        c.phrase = "hit";
        c.occurrences = "6";
        expectFail(tmp, c, IllegalArgumentException.class, "must be 1 to 5");
    }

    @Test
    void labelDisagreementFails(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.goldLabel = "INFRA_NETWORK";
        expectFail(tmp, c, IllegalArgumentException.class, "label differs");
    }

    @Test
    void unknownLabelStringFails(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.label = "FOO";
        expectFail(tmp, c, IllegalArgumentException.class, "unknown label");
    }

    @Test
    void goldRowMissingFails(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.skipGold = true;
        expectFail(tmp, c, IllegalArgumentException.class, "no gold row");
    }

    @Test
    void extraGoldRowFails(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.extraGold = true;
        expectFail(tmp, c, IllegalArgumentException.class, "without a manifest row");
    }

    @Test
    void invalidGoldRowFails(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.valid = "no";
        expectFail(tmp, c, IllegalArgumentException.class, "not valid");
    }

    @Test
    void badScoredFlagFails(@TempDir Path tmp) throws IOException {
        C c = new C();
        c.scored = "maybe";
        expectFail(tmp, c, IllegalArgumentException.class, "yes or no");
    }
}
