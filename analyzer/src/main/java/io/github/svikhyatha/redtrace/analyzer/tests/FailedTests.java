package io.github.svikhyatha.redtrace.analyzer.tests;

import io.github.svikhyatha.redtrace.analyzer.LogCleaner;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the names of the failed tests from a Maven Surefire log (D-074). A test that failed an assertion, threw an
 * exception or timed out counts. The names are kept as Surefire prints them, so a parameterized invocation keeps its
 * index ({@code Class.method(String)[3]}) and a nested class keeps {@code Outer$Inner}.
 *
 * <p>New code for flaky-test detection; the frozen analyzer classes are not used or changed, only LogCleaner is called.
 */
public final class FailedTests {

    /** At most this many names are returned, so one broken build cannot store thousands. */
    public static final int MAX_TESTS = 100;

    /** Surefire 3: "[ERROR] pkg.Class.method -- Time elapsed: 0.009 s <<< FAILURE!" (ERROR for exceptions). */
    private static final Pattern SUREFIRE_3 =
            Pattern.compile("^\\[ERROR\\] (.+?) -- Time elapsed: [\\d.,]+ s <<< (?:FAILURE|ERROR)!$");

    /** Surefire 2: "[ERROR] method(pkg.Class)  Time elapsed: 0.009 s  <<< FAILURE!". */
    private static final Pattern SUREFIRE_2 = Pattern.compile(
            "^\\[ERROR\\] ([\\w$]+)\\(([\\w$.]+)\\)\\s+Time elapsed: [\\d.,]+ (?:s|sec)\\s+<<< (?:FAILURE|ERROR)!$");

    /** Start of the summary lists at the end of a Surefire run. */
    private static final Pattern SUMMARY_START = Pattern.compile("^\\[ERROR\\] (?:Failures|Errors):\\s*$");

    /** One summary entry: "[ERROR]   Class.method:12 message" (the line number is optional). */
    private static final Pattern SUMMARY_ENTRY = Pattern.compile("^\\[ERROR\\] {3}([\\w$]+(?:\\.[\\w$]+)+)(?::\\d+)?(?:\\s.*)?$");

    private FailedTests() {
    }

    /**
     * The failed tests of a log, in the order they first appear, without repeats. The per-test lines are used; only
     * when a log has none is the summary at the end read (it names fewer details, for example no invocation index).
     */
    public static List<String> from(String log) {
        Objects.requireNonNull(log, "log");
        List<String> lines = LogCleaner.cleanLines(log);
        Set<String> names = new LinkedHashSet<>();
        for (String line : lines) {
            Matcher m3 = SUREFIRE_3.matcher(line);
            if (m3.matches() && !m3.group(1).startsWith("Tests run:")) {
                names.add(m3.group(1));
                continue;
            }
            Matcher m2 = SUREFIRE_2.matcher(line);
            if (m2.matches()) {
                names.add(m2.group(2) + "." + m2.group(1));
            }
        }
        if (names.isEmpty()) {
            names.addAll(fromSummary(lines));
        }
        List<String> result = new ArrayList<>(names);
        return List.copyOf(result.subList(0, Math.min(result.size(), MAX_TESTS)));
    }

    private static Set<String> fromSummary(List<String> lines) {
        Set<String> names = new LinkedHashSet<>();
        boolean inSummary = false;
        for (String line : lines) {
            if (SUMMARY_START.matcher(line).matches()) {
                inSummary = true;
                continue;
            }
            if (!inSummary) {
                continue;
            }
            Matcher entry = SUMMARY_ENTRY.matcher(line);
            if (entry.matches()) {
                names.add(entry.group(1));
            } else if (!line.startsWith("[ERROR]     ")) {
                // Deeper indented lines ("Run 1: ...") belong to the entry above; anything else ends the list.
                inSummary = false;
            }
        }
        return names;
    }
}
