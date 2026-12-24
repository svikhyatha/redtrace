package io.github.svikhyatha.redtrace.github;

import io.github.svikhyatha.redtrace.analyses.AnalysisResponse;
import io.github.svikhyatha.redtrace.flaky.FlakyTest;
import java.util.List;
import java.util.Map;

/** The titles and Markdown summaries of the check runs Redtrace posts. */
final class CheckRunText {
    /** The name of the check run posted when a re-run pass shows flaky tests (D-074). */
    static final String FLAKY_NAME = "Redtrace flaky tests";
    /** Added to a failure's check run when one of its failed tests was flaky before (D-074, wording by the owner). */
    static final String KNOWN_FLAKY = "This test has been flaky before. A re-run may help, but this could still be a real bug.";
    private static final int MAX_LINE = 1000;
    private static final int MAX_TITLE_NAME = 150;

    private CheckRunText() {
    }

    static String title(AnalysisResponse a) {
        return "UNKNOWN".equals(a.failureClass()) ? "No rule matched" : a.failureClass();
    }

    /** Log text goes only inside a code block, with backticks replaced, so it cannot close the block. */
    static String summary(AnalysisResponse a) {
        StringBuilder s = new StringBuilder();
        if (a.failingStep() != null) {
            s.append("Failed step:\n```text\n").append(safe(a.failingStep())).append("\n```\n\n");
        }
        s.append("UNKNOWN".equals(a.failureClass())
                ? "No rule matched. The last lines before the failure:\n"
                : "Evidence lines:\n");
        s.append("```text\n");
        for (String line : a.evidence()) {
            s.append(safe(line)).append('\n');
        }
        s.append("```\n\n");
        if (a.fingerprint() != null) {
            s.append("Fingerprint `").append(a.fingerprint(), 0, Math.min(12, a.fingerprint().length()))
                    .append("`. ");
        }
        s.append("Redtrace analysis ").append(a.id())
                .append(". Found by fixed rules; no AI. Redtrace never fails a build: this check is neutral.");
        return s.toString();
    }

    /** The summary of a failure whose failed tests include tests that were flaky before: the note comes first. */
    static String summary(AnalysisResponse a, List<FlakyTest> knownFlaky) {
        if (knownFlaky.isEmpty()) {
            return summary(a);
        }
        StringBuilder s = new StringBuilder("**").append(KNOWN_FLAKY).append("**\n\n");
        for (FlakyTest f : knownFlaky) {
            s.append("- `").append(safe(f.test())).append("`: failed ").append(times(f.failedThenPassed()))
                    .append(", passed on re-run (").append(f.runs()).append(f.runs() == 1 ? " run" : " runs")
                    .append(")\n");
        }
        return s.append('\n').append(summary(a)).toString();
    }

    static String flakyTitle(Map<String, Integer> tests) {
        if (tests.size() == 1) {
            String name = shortName(tests.keySet().iterator().next());
            return "Flaky test: " + (name.length() > MAX_TITLE_NAME ? name.substring(0, MAX_TITLE_NAME) + "..." : name);
        }
        return tests.size() + " flaky tests";
    }

    static String flakySummary(Map<String, Integer> tests) {
        StringBuilder s = new StringBuilder("These tests failed in an earlier attempt of this job and passed on a re-run "
                + "of the same commit:\n\n");
        tests.forEach((test, n) -> s.append("- `").append(safe(test)).append("` failed ").append(times(n))
                .append(", passed on re-run\n"));
        return s.append("\nA flaky test can still hide a real bug. Found by a fixed rule; no AI. ")
                .append("Redtrace never fails a build: this check is neutral.").toString();
    }

    private static String times(int n) {
        return n == 1 ? "1 time" : n + " times";
    }

    /** The test name without its package: the last part that starts with an upper-case letter. */
    private static String shortName(String test) {
        String[] parts = test.split("\\.");
        for (int i = 0; i < parts.length; i++) {
            if (!parts[i].isEmpty() && Character.isUpperCase(parts[i].charAt(0))) {
                return safe(String.join(".", java.util.Arrays.copyOfRange(parts, i, parts.length)));
            }
        }
        return safe(test);
    }

    private static String safe(String line) {
        String s = line.replace('`', '\'');
        return s.length() > MAX_LINE ? s.substring(0, MAX_LINE) + " [cut]" : s;
    }
}
