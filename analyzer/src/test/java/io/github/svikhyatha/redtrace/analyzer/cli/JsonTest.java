package io.github.svikhyatha.redtrace.analyzer.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class JsonTest {
    @Test
    void plainTextIsQuoted() {
        assertEquals("\"hello\"", Json.quote("hello"));
        assertEquals("\"\"", Json.quote(""));
    }

    @Test
    void quotesAndBackslashesAreEscaped() {
        assertEquals("\"say \\\"hi\\\" C:\\\\dir\"", Json.quote("say \"hi\" C:\\dir"));
    }

    @Test
    void controlCharactersAreEscaped() {
        assertEquals("\"a\\nb\\tc\\rd\"", Json.quote("a\nb\tc\rd"));
        assertEquals("\"\\u0001\\u001b\"", Json.quote("\u0001\u001B"));
    }

    @Test
    void nonAsciiAndSlashStayAsTheyAre() {
        assertEquals("\"caf\u00e9 a/b <x>\"", Json.quote("caf\u00e9 a/b <x>"));
    }
}
