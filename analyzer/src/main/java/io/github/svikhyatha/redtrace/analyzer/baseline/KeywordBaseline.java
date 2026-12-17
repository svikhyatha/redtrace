package io.github.svikhyatha.redtrace.analyzer.baseline;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * B2: frozen keyword baseline. Case-sensitive substring matching. Only lines containing at least
 * one filter token are inspected. The official result uses the fixed priority order from the
 * rules file: the first class with a match wins and its first matching line is the excerpt.
 */
public final class KeywordBaseline implements Baseline {
    /** Matches of one class: number of matching lines and the first one. */
    public record ClassMatch(int lines, String firstLine) {}

    private final KeywordRules rules;

    public KeywordBaseline(KeywordRules rules) {
        this.rules = Objects.requireNonNull(rules, "rules");
    }

    @Override
    public String name() {
        return "B2";
    }

    /** Every class with at least one match. Single source of truth for analyze() and later reports. */
    public Map<FailureClass, ClassMatch> allMatches(List<String> cleanedLines) {
        Objects.requireNonNull(cleanedLines, "cleanedLines");
        Map<FailureClass, ClassMatch> out = new EnumMap<>(FailureClass.class);
        for (String line : cleanedLines) {
            if (!passesFilter(line)) {
                continue;
            }
            for (FailureClass c : rules.priority()) {
                if (containsAny(line, rules.keywords(c))) {
                    ClassMatch old = out.get(c);
                    out.put(c, old == null ? new ClassMatch(1, line)
                            : new ClassMatch(old.lines() + 1, old.firstLine()));
                }
            }
        }
        return out;
    }

    @Override
    public BaselineResult analyze(List<String> cleanedLines) {
        Map<FailureClass, ClassMatch> matches = allMatches(cleanedLines);
        for (FailureClass c : rules.priority()) {
            ClassMatch m = matches.get(c);
            if (m != null) {
                return new BaselineResult(c, List.of(m.firstLine()));
            }
        }
        return new BaselineResult(FailureClass.UNKNOWN, List.of());
    }

    private boolean passesFilter(String line) {
        return containsAny(line, rules.filters());
    }

    private static boolean containsAny(String line, List<String> needles) {
        for (String s : needles) {
            if (line.contains(s)) {
                return true;
            }
        }
        return false;
    }
}
