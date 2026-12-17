package io.github.svikhyatha.redtrace.analyzer.eval;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Small strict CSV reader for the eval files. Supports quoted fields, commas, doubled quotes and
 * line breaks inside quotes, LF/CRLF. Blank lines are skipped. The first row is the header; every
 * later row must have exactly as many fields. Anything else fails loudly.
 */
public final class CsvParser {
    private CsvParser() {}

    /** Reads a UTF-8 file (strict) and strips a leading BOM. */
    public static List<Map<String, String>> read(Path file) throws IOException {
        String text = Files.readString(file, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        return parse(text);
    }

    public static List<Map<String, String>> parse(String text) {
        Objects.requireNonNull(text, "text");
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        boolean quoted = false;
        boolean inQuotes = false;
        int i = 0;
        int n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && text.charAt(i + 1) == '"') {
                        f.append('"');
                        i += 2;
                        continue;
                    }
                    inQuotes = false;
                    i++;
                    if (i < n) {
                        char d = text.charAt(i);
                        if (d != ',' && d != '\r' && d != '\n') {
                            throw new IllegalArgumentException("CSV: text after closing quote, row " + (rows.size() + 1));
                        }
                    }
                    continue;
                }
                f.append(c);
                i++;
            } else if (c == '"') {
                if (f.length() > 0 || quoted) {
                    throw new IllegalArgumentException("CSV: quote inside unquoted field, row " + (rows.size() + 1));
                }
                inQuotes = true;
                quoted = true;
                i++;
            } else if (c == ',') {
                row.add(f.toString());
                f.setLength(0);
                quoted = false;
                i++;
            } else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < n && text.charAt(i + 1) == '\n') {
                    i++;
                }
                i++;
                boolean blank = row.isEmpty() && f.length() == 0 && !quoted;
                if (!blank) {
                    row.add(f.toString());
                    rows.add(row);
                }
                row = new ArrayList<>();
                f.setLength(0);
                quoted = false;
            } else {
                f.append(c);
                i++;
            }
        }
        if (inQuotes) {
            throw new IllegalArgumentException("CSV: unterminated quote");
        }
        if (!row.isEmpty() || f.length() > 0 || quoted) {
            row.add(f.toString());
            rows.add(row);
        }
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("CSV: no header row");
        }
        List<String> header = rows.get(0);
        for (int a = 0; a < header.size(); a++) {
            if (header.get(a).isEmpty()) {
                throw new IllegalArgumentException("CSV: empty header name at column " + (a + 1));
            }
            if (header.indexOf(header.get(a)) != a) {
                throw new IllegalArgumentException("CSV: duplicate header name: " + header.get(a));
            }
        }
        List<Map<String, String>> out = new ArrayList<>();
        for (int r = 1; r < rows.size(); r++) {
            List<String> values = rows.get(r);
            if (values.size() != header.size()) {
                throw new IllegalArgumentException("CSV: data row " + r + " has " + values.size()
                        + " fields, expected " + header.size());
            }
            Map<String, String> m = new LinkedHashMap<>();
            for (int a = 0; a < header.size(); a++) {
                m.put(header.get(a), values.get(a));
            }
            out.add(m);
        }
        return out;
    }
}
