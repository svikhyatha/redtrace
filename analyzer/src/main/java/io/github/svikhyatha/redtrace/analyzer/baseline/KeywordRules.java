package io.github.svikhyatha.redtrace.analyzer.baseline;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Rules for B2, parsed from the frozen file eval/baselines/b2-keywords.txt.
 * Line kinds: FILTER|token, PRIORITY|A,B,C,D,E, and CLASS|keyword. Blank lines and lines
 * starting with '#' are ignored. Anything else fails loudly with its line number.
 */
public final class KeywordRules {
    private final List<String> filters;
    private final List<FailureClass> priority;
    private final Map<FailureClass, List<String>> keywords;

    private KeywordRules(List<String> filters, List<FailureClass> priority,
                         Map<FailureClass, List<String>> keywords) {
        this.filters = filters;
        this.priority = priority;
        this.keywords = keywords;
    }

    public List<String> filters() {
        return filters;
    }

    public List<FailureClass> priority() {
        return priority;
    }

    public List<String> keywords(FailureClass c) {
        return keywords.getOrDefault(c, List.of());
    }

    public static KeywordRules load(Path file) throws IOException {
        String text = Files.readString(file, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        return parse(List.of(text.split("\r?\n", -1)));
    }

    public static KeywordRules parse(List<String> lines) {
        Objects.requireNonNull(lines, "lines");
        List<String> filters = new ArrayList<>();
        List<FailureClass> priority = null;
        Map<FailureClass, List<String>> keywords = new EnumMap<>(FailureClass.class);
        int n = 0;
        for (String line : lines) {
            n++;
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int bar = line.indexOf('|');
            if (bar <= 0 || bar == line.length() - 1) {
                throw new IllegalArgumentException("line " + n + ": expected KIND|value: " + line);
            }
            String kind = line.substring(0, bar);
            String value = line.substring(bar + 1);
            if (kind.equals("FILTER")) {
                filters.add(value);
            } else if (kind.equals("PRIORITY")) {
                if (priority != null) {
                    throw new IllegalArgumentException("line " + n + ": second PRIORITY line");
                }
                priority = parsePriority(n, value);
            } else {
                FailureClass c = classOf(n, kind);
                keywords.computeIfAbsent(c, k -> new ArrayList<>()).add(value);
            }
        }
        if (filters.isEmpty()) {
            throw new IllegalArgumentException("no FILTER lines");
        }
        if (priority == null) {
            throw new IllegalArgumentException("no PRIORITY line");
        }
        for (FailureClass c : priority) {
            if (!keywords.containsKey(c)) {
                throw new IllegalArgumentException("no keywords for class " + c);
            }
        }
        Map<FailureClass, List<String>> frozen = new EnumMap<>(FailureClass.class);
        keywords.forEach((c, v) -> frozen.put(c, List.copyOf(v)));
        return new KeywordRules(List.copyOf(filters), List.copyOf(priority), frozen);
    }

    private static FailureClass classOf(int n, String kind) {
        try {
            FailureClass c = FailureClass.valueOf(kind);
            if (c != FailureClass.UNKNOWN) {
                return c;
            }
        } catch (IllegalArgumentException e) {
            // fall through to the loud error below
        }
        throw new IllegalArgumentException("line " + n + ": unknown line kind: " + kind);
    }

    private static List<FailureClass> parsePriority(int n, String value) {
        List<FailureClass> out = new ArrayList<>();
        Set<FailureClass> seen = EnumSet.noneOf(FailureClass.class);
        for (String part : value.split(",", -1)) {
            FailureClass c = classOf(n, part);
            if (!seen.add(c)) {
                throw new IllegalArgumentException("line " + n + ": class twice in PRIORITY: " + part);
            }
            out.add(c);
        }
        return out;
    }
}
