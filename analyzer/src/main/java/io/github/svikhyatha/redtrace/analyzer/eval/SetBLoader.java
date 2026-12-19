package io.github.svikhyatha.redtrace.analyzer.eval;

import io.github.svikhyatha.redtrace.analyzer.LogCleaner;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Loads one split of Set B. The manifest (eval/set-b/manifest.csv, in git) names every case with its
 * split, class and gold phrase. The logs live outside git in a data folder, as fixtures/KNN.zip, with
 * fixtures-index.csv written by collect.ps1 (sha256, zip entry, phrase line count).
 *
 * Only the files of the requested split are opened. Loading "dev" never reads a held-out log.
 * Every integrity rule fails loudly: unknown split or class, duplicate case, missing index row, wrong
 * hash, missing entry, invalid UTF-8, gold phrase outside 1..5 lines or different from the index.
 * A job is repo "redtrace-setb", run id = case id, job name "build".
 */
public final class SetBLoader {
    public static final String REPO = "redtrace-setb";
    public static final String JOB = "build";

    private SetBLoader() {}

    public static List<SetAJob> load(Path setBDir, Path dataDir, String split) throws IOException {
        if (!split.equals("dev") && !split.equals("heldout")) {
            throw new IllegalArgumentException("split must be dev or heldout: " + split);
        }
        List<Map<String, String>> manifest = CsvParser.read(setBDir.resolve("manifest.csv"));
        List<Map<String, String>> index = CsvParser.read(dataDir.resolve("fixtures-index.csv"));
        Map<String, Map<String, String>> indexById = new HashMap<>();
        for (Map<String, String> r : index) {
            String id = col(r, "case_id");
            if (indexById.put(id, r) != null) {
                throw new IllegalArgumentException("duplicate index row: " + id);
            }
        }
        Set<String> seen = new HashSet<>();
        List<SetAJob> jobs = new ArrayList<>();
        for (Map<String, String> m : manifest) {
            String id = col(m, "case_id");
            if (!seen.add(id)) {
                throw new IllegalArgumentException("duplicate manifest row: " + id);
            }
            String rowSplit = col(m, "split");
            if (!rowSplit.equals("dev") && !rowSplit.equals("heldout")) {
                throw new IllegalArgumentException("unknown split '" + rowSplit + "': " + id);
            }
            if (!rowSplit.equals(split)) {
                continue;
            }
            FailureClass label;
            try {
                label = FailureClass.valueOf(col(m, "class"));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("unknown class '" + col(m, "class") + "': " + id);
            }
            String phrase = col(m, "gold_phrase");
            if (phrase.isEmpty()) {
                throw new IllegalArgumentException("empty gold phrase: " + id);
            }
            Map<String, String> ix = indexById.get(id);
            if (ix == null) {
                throw new IllegalArgumentException("no index row for: " + id);
            }
            List<String> lines = LogCleaner.cleanLines(SetALoader.decode(readLog(dataDir, id, ix), id));
            checkPhrase(phrase, lines, col(ix, "occurrences"), id);
            jobs.add(new SetAJob(REPO, id, JOB, label, phrase, lines));
        }
        return jobs;
    }

    private static void checkPhrase(String phrase, List<String> lines, String recorded, String id) {
        int actual = 0;
        for (String line : lines) {
            if (line.contains(phrase)) {
                actual++;
            }
        }
        if (actual < 1 || actual > 5) {
            throw new IllegalArgumentException("gold phrase occurs in " + actual + " lines, must be 1 to 5: " + id);
        }
        int rec;
        try {
            rec = Integer.parseInt(recorded);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("occurrences is not a number: " + id);
        }
        if (rec != actual) {
            throw new IllegalArgumentException("gold phrase occurs in " + actual + " lines, index says " + rec + ": " + id);
        }
    }

    private static byte[] readLog(Path dataDir, String id, Map<String, String> ix) throws IOException {
        if (!id.matches("k\\d\\d")) {
            throw new IllegalArgumentException("case id must look like k01: " + id);
        }
        Path source = dataDir.resolve("fixtures").resolve(id + ".zip");
        if (!Files.isRegularFile(source)) {
            throw new IllegalArgumentException("log not found: " + source);
        }
        byte[] sourceBytes = Files.readAllBytes(source);
        if (!SetALoader.sha256(sourceBytes).equalsIgnoreCase(col(ix, "source_sha256"))) {
            throw new IllegalArgumentException("sha256 mismatch: " + id);
        }
        String entryName = col(ix, "entry");
        try (ZipFile zip = new ZipFile(source.toFile())) {
            ZipEntry e = zip.getEntry(entryName);
            if (e == null) {
                throw new IllegalArgumentException("zip entry not found: " + entryName + " in " + id);
            }
            return zip.getInputStream(e).readAllBytes();
        }
    }

    private static String col(Map<String, String> row, String name) {
        String v = row.get(name);
        if (v == null) {
            throw new IllegalArgumentException("missing column: " + name);
        }
        return v;
    }
}
