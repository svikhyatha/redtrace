package io.github.svikhyatha.redtrace.analyzer.eval;

import io.github.svikhyatha.redtrace.analyzer.LogCleaner;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Loads Set A from eval/set-a/manifest.csv and evidence-gold.csv plus the log files in a fixtures
 * folder (outside git). Every integrity rule fails loudly: wrong file hash, wrong entry size,
 * missing entry, label disagreement, gold row missing or extra, gold phrase count different from
 * the recorded count or outside 1..5.
 */
public final class SetALoader {
    private SetALoader() {}

    public static List<SetAJob> load(Path setADir, Path fixturesDir) throws IOException {
        List<Map<String, String>> manifest = CsvParser.read(setADir.resolve("manifest.csv"));
        List<Map<String, String>> gold = CsvParser.read(setADir.resolve("evidence-gold.csv"));
        Map<String, Map<String, String>> goldByKey = new HashMap<>();
        for (Map<String, String> g : gold) {
            String key = key(col(g, "run_id"), col(g, "job_name"));
            if (goldByKey.put(key, g) != null) {
                throw new IllegalArgumentException("duplicate gold row: " + key);
            }
        }
        Set<String> seen = new HashSet<>();
        List<SetAJob> jobs = new ArrayList<>();
        for (Map<String, String> m : manifest) {
            String repo = col(m, "repo");
            String runId = col(m, "run_id");
            String jobName = col(m, "job_name");
            String where = runId + " / " + jobName;
            if (!seen.add(key(runId, jobName))) {
                throw new IllegalArgumentException("duplicate manifest row: " + where);
            }
            Map<String, String> g = goldByKey.get(key(runId, jobName));
            if (g == null) {
                throw new IllegalArgumentException("no gold row for: " + where);
            }
            FailureClass label = labelOf(col(m, "label"), where);
            if (label != labelOf(col(g, "label"), where)) {
                throw new IllegalArgumentException("label differs between manifest and gold: " + where);
            }
            byte[] data = readLog(fixturesDir, m, where);
            List<String> lines = LogCleaner.cleanLines(decode(data, where));
            jobs.add(new SetAJob(repo, runId, jobName, label, goldPhrase(g, lines, where), lines));
        }
        if (seen.size() != goldByKey.size()) {
            throw new IllegalArgumentException("gold file has rows without a manifest row");
        }
        return jobs;
    }

    private static String goldPhrase(Map<String, String> g, List<String> lines, String where) {
        String scored = col(g, "scored_for_evidence");
        if (scored.equals("no")) {
            return null;
        }
        if (!scored.equals("yes")) {
            throw new IllegalArgumentException("scored_for_evidence must be yes or no: " + where);
        }
        if (!col(g, "valid").equals("yes")) {
            throw new IllegalArgumentException("gold row is not valid: " + where);
        }
        String phrase = col(g, "phrase");
        if (phrase.isEmpty()) {
            throw new IllegalArgumentException("empty gold phrase: " + where);
        }
        int recorded;
        try {
            recorded = Integer.parseInt(col(g, "occurrences"));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("occurrences is not a number: " + where);
        }
        int actual = 0;
        for (String line : lines) {
            if (line.contains(phrase)) {
                actual++;
            }
        }
        if (actual < 1 || actual > 5) {
            throw new IllegalArgumentException("gold phrase occurs in " + actual + " lines, must be 1 to 5: " + where);
        }
        if (actual != recorded) {
            throw new IllegalArgumentException("gold phrase occurs in " + actual + " lines, file says "
                    + recorded + ": " + where);
        }
        return phrase;
    }

    private static byte[] readLog(Path fixturesDir, Map<String, String> m, String where) throws IOException {
        String sourceFile = col(m, "source_file");
        if (sourceFile.isEmpty() || sourceFile.contains("/") || sourceFile.contains("\\")
                || sourceFile.equals("..") || sourceFile.equals(".")) {
            throw new IllegalArgumentException("source_file must be a plain file name: " + where);
        }
        Path source = fixturesDir.resolve(sourceFile);
        if (!Files.isRegularFile(source)) {
            throw new IllegalArgumentException("source file not found: " + source + " (" + where + ")");
        }
        byte[] sourceBytes = Files.readAllBytes(source);
        String expectedSha = col(m, "source_sha256");
        if (!sha256(sourceBytes).equalsIgnoreCase(expectedSha)) {
            throw new IllegalArgumentException("sha256 mismatch for " + sourceFile + ": " + where);
        }
        byte[] data;
        if (sourceFile.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            String entryName = col(m, "entry");
            try (ZipFile zip = new ZipFile(source.toFile())) {
                ZipEntry e = zip.getEntry(entryName);
                if (e == null) {
                    throw new IllegalArgumentException("zip entry not found: " + entryName + " in " + sourceFile);
                }
                data = zip.getInputStream(e).readAllBytes();
            }
        } else {
            data = sourceBytes;
        }
        long expectedBytes;
        try {
            expectedBytes = Long.parseLong(col(m, "entry_bytes"));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("entry_bytes is not a number: " + where);
        }
        if (data.length != expectedBytes) {
            throw new IllegalArgumentException("entry_bytes mismatch (file " + data.length + ", manifest "
                    + expectedBytes + "): " + where);
        }
        return data;
    }

    private static String decode(byte[] data, String where) throws IOException {
        try {
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data)).toString();
            return text.startsWith("\uFEFF") ? text.substring(1) : text;
        } catch (CharacterCodingException e) {
            throw new IOException("log is not valid UTF-8: " + where, e);
        }
    }

    private static FailureClass labelOf(String s, String where) {
        try {
            return FailureClass.valueOf(s);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("unknown label '" + s + "': " + where);
        }
    }

    private static String col(Map<String, String> row, String name) {
        String v = row.get(name);
        if (v == null) {
            throw new IllegalArgumentException("missing column: " + name);
        }
        return v;
    }

    private static String key(String runId, String jobName) {
        return runId + "\u0000" + jobName;
    }

    static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
