package io.redtrace.setb;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class StatusTextTest {

    @Test
    void describesGatewayTimeout() {
        assertEquals("504 Gateway Timeout", StatusText.of(504));
    }
}
