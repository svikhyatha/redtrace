package io.github.svikhyatha.redtrace.analyzer;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The fixed log-line cleanup defined in docs/EVALUATION.md section 3.
 *
 * <p>Three steps, in this order: strip the leading log timestamp, strip ANSI color codes, trim
 * whitespace. Nothing else: no case folding, no other regex, no stemming. Scoring and the
 * baselines both use this class, so they cannot drift apart.
 */
public final class LogCleaner {

    /** A GitHub Actions log timestamp at the start of a line, followed by one space. */
    private static final Pattern LEADING_TIMESTAMP =
            Pattern.compile("^\\d{4}-\\d\\d-\\d\\dT[\\d:.]+Z ");

    /** An ANSI color or style sequence such as ESC[31m or ESC[0m. */
    private static final Pattern ANSI_COLOR = Pattern.compile("\u001B\\[[0-9;]*m");

    private static final Pattern LINE_BREAK = Pattern.compile("\r?\n");

    private LogCleaner() {
    }

    /** Cleans one log line. */
    public static String cleanLine(String line) {
        Objects.requireNonNull(line, "line");
        String withoutTimestamp = LEADING_TIMESTAMP.matcher(line).replaceFirst("");
        String withoutAnsi = ANSI_COLOR.matcher(withoutTimestamp).replaceAll("");
        return withoutAnsi.strip();
    }

    /**
     * Splits a log on LF or CRLF and cleans every line. A log that ends with a line break keeps a
     * final empty line.
     */
    public static List<String> cleanLines(String logText) {
        Objects.requireNonNull(logText, "logText");
        String[] rawLines = LINE_BREAK.split(logText, -1);
        List<String> cleaned = new ArrayList<>(rawLines.length);
        for (String rawLine : rawLines) {
            cleaned.add(cleanLine(rawLine));
        }
        return cleaned;
    }
}
