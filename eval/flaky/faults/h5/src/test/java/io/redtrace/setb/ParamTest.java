package io.redtrace.setb;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Redtrace flaky case h5: the third invocation fails on attempt 1 only. */
class ParamTest {

    private static int attempt() {
        return Integer.parseInt(System.getenv().getOrDefault("GITHUB_RUN_ATTEMPT", "1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "2", "3"})
    void parsesNumbers(String text) {
        assertTrue(Integer.parseInt(text) > 0);
        assertTrue(!"3".equals(text) || attempt() >= 2, "simulated flaky failure on attempt " + attempt());
    }
}
