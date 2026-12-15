package io.github.svikhyatha.redtrace.githubclient;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class WaitEventTest {

    @Test
    void stripsQueryAndFragmentFromThePath() {
        WaitEvent event = new WaitEvent(
                WaitEvent.Reason.THROTTLE, 0, Duration.ofSeconds(1), "/repos/o/r/actions/runs?token=SECRET&page=2#frag");
        assertEquals("/repos/o/r/actions/runs", event.path());
    }

    @Test
    void leavesAPlainPathUnchanged() {
        WaitEvent event = new WaitEvent(WaitEvent.Reason.RETRY_TRANSIENT, 2, Duration.ofMillis(200), "/rate_limit");
        assertEquals("/rate_limit", event.path());
        assertEquals(2, event.attempt());
    }
}