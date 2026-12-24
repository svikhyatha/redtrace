package io.redtrace.setb;

import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Redtrace flaky case h6: times out on attempt 1, answers at once on attempt 2. */
class TimeoutTest {

    private static int attempt() {
        return Integer.parseInt(System.getenv().getOrDefault("GITHUB_RUN_ATTEMPT", "1"));
    }

    @Test
    @Timeout(value = 1, unit = TimeUnit.SECONDS)
    void respondsInTime() throws InterruptedException {
        if (attempt() == 1) {
            Thread.sleep(3000);
        }
    }
}
