package io.github.svikhyatha.redtrace.analyzer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class LogCleanerTest {

    private static final String ESC = "\u001B";

    @Test
    void stripsLeadingTimestamp() {
        assertEquals("Hello", LogCleaner.cleanLine("2026-12-11T17:53:28.1234567Z Hello"));
    }

    @Test
    void stripsTimestampWithoutFraction() {
        assertEquals("Hello", LogCleaner.cleanLine("2026-12-11T17:53:28Z Hello"));
    }

    @Test
    void keepsLineWithoutTimestamp() {
        assertEquals("Hello", LogCleaner.cleanLine("Hello"));
    }

    @Test
    void keepsTimestampThatIsNotFollowedBySpace() {
        assertEquals("2026-12-11T17:53:28.1234567Z", LogCleaner.cleanLine("2026-12-11T17:53:28.1234567Z"));
    }

    @Test
    void keepsTimestampThatIsNotAtTheStart() {
        assertEquals("x 2026-12-11T17:53:28Z y", LogCleaner.cleanLine("x 2026-12-11T17:53:28Z y"));
    }

    @Test
    void stripsAnsiColorCodes() {
        assertEquals("ERROR failed", LogCleaner.cleanLine(ESC + "[31mERROR" + ESC + "[0m failed"));
    }

    @Test
    void stripsAnsiWithSeveralParametersAndWithNone() {
        assertEquals("X", LogCleaner.cleanLine(ESC + "[1;31mX" + ESC + "[m"));
    }

    @Test
    void trimsWhitespace() {
        assertEquals("text", LogCleaner.cleanLine("   text \t"));
    }

    @Test
    void appliesTimestampThenAnsiThenTrim() {
        String line = "2026-12-11T17:53:28.5Z   " + ESC + "[32m ok " + ESC + "[0m  ";
        assertEquals("ok", LogCleaner.cleanLine(line));
    }

    @Test
    void doesNotChangeCase() {
        assertEquals("ERROR Error: error:", LogCleaner.cleanLine("ERROR Error: error:"));
    }

    @Test
    void realisticMavenFailureLineKeepsItsEvidencePhrase() {
        String line = "2026-12-11T18:19:09.1234567Z [ERROR] Failed to execute goal "
                + "org.apache.maven.plugins:maven-checkstyle-plugin:3.4.0:check (checkstyle) on project druid: "
                + "You have 1 Checkstyle violation. -> [Help 1]";
        assertTrue(LogCleaner.cleanLine(line).contains("You have 1 Checkstyle violation"));
        assertTrue(LogCleaner.cleanLine(line).startsWith("[ERROR] Failed to execute goal"));
    }

    @Test
    void splitsOnLfAndCrlf() {
        assertEquals(List.of("a", "b", "c"), LogCleaner.cleanLines("a\r\nb\nc"));
    }

    @Test
    void cleansEveryLine() {
        String log = "2026-12-11T17:53:28Z  " + ESC + "[31mA" + ESC + "[0m\r\n2026-12-11T17:53:29Z B";
        assertEquals(List.of("A", "B"), LogCleaner.cleanLines(log));
    }

    @Test
    void keepsFinalEmptyLineWhenLogEndsWithLineBreak() {
        assertEquals(List.of("a", ""), LogCleaner.cleanLines("a\n"));
    }

    @Test
    void emptyLogIsOneEmptyLine() {
        assertEquals(List.of(""), LogCleaner.cleanLines(""));
    }

    @Test
    void rejectsNull() {
        assertThrows(NullPointerException.class, () -> LogCleaner.cleanLine(null));
        assertThrows(NullPointerException.class, () -> LogCleaner.cleanLines(null));
    }
}
