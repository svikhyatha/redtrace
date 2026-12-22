package io.github.svikhyatha.redtrace.github;

import io.github.svikhyatha.redtrace.analyses.AnalysisResponse;

/** The title and Markdown summary of the check run Redtrace posts for one analysis. */
final class CheckRunText {
    private static final int MAX_LINE = 1000;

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

    private static String safe(String line) {
        String s = line.replace('`', '\'');
        return s.length() > MAX_LINE ? s.substring(0, MAX_LINE) + " [cut]" : s;
    }
}
