package io.redtrace.setb;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Redtrace flaky case c3: a real error (exception) on every attempt. */
class ParserErrorTest {

    @Test
    void parsesBlankInput() {
        assertEquals(0, Integer.parseInt(""));
    }
}
