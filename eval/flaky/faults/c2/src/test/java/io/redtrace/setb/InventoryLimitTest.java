package io.redtrace.setb;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Redtrace flaky case c2: a real failure on every attempt. */
class InventoryLimitTest {

    @Test
    void rejectsNegativeStock() {
        int stock = Math.max(-1, -5);
        assertEquals(0, stock, "negative stock must be rejected");
    }
}
