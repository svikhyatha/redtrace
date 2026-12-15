package io.github.svikhyatha.redtrace.harvester;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class HarvestOptionsTest {

    private static HarvestOptions parse(String... args) {
        return HarvestOptions.parse(args);
    }

    private static String message(String... args) {
        return assertThrows(IllegalArgumentException.class, () -> HarvestOptions.parse(args)).getMessage();
    }

    @Test
    void usesDefaults() {
        HarvestOptions options = parse("--repo", "octo/demo", "--data-dir", "data");
        assertEquals("octo", options.owner());
        assertEquals("demo", options.repo());
        assertEquals(10, options.maxRuns());
        assertEquals(40, options.maxApiRequests());
        assertEquals(Duration.ofMinutes(2), options.maxRateLimitWait());
        assertEquals(64L * 1024 * 1024, options.maxLogBytes());
        assertTrue(options.tokenEnv().isEmpty());
        assertTrue(options.dataDir().isAbsolute());
    }

    @Test
    void parsesAllOptions() {
        HarvestOptions options = parse(
                "--repo", "octo/demo", "--data-dir", "data", "--max-runs", "25", "--max-requests", "500",
                "--max-rate-wait-minutes", "0", "--max-log-mb", "8", "--token-env", "MY_TOKEN_VAR");
        assertEquals(25, options.maxRuns());
        assertEquals(500, options.maxApiRequests());
        assertEquals(Duration.ZERO, options.maxRateLimitWait());
        assertEquals(8L * 1024 * 1024, options.maxLogBytes());
        assertEquals(Optional.of("MY_TOKEN_VAR"), options.tokenEnv());
    }

    @Test
    void requiresRepoAndDataDir() {
        assertTrue(message("--data-dir", "data").contains("--repo"));
        assertTrue(message("--repo", "octo/demo").contains("--data-dir"));
    }

    @Test
    void rejectsMalformedRepositories() {
        for (String bad : new String[] {"nodash", "a/b/c", "/b", "a/", "a/..", "x y/z"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> HarvestOptions.parse(new String[] {"--repo", bad, "--data-dir", "data"}), bad);
        }
    }

    @Test
    void enforcesNumberBounds() {
        for (String bad : new String[] {"0", "101", "abc", "-1", ""}) {
            assertThrows(IllegalArgumentException.class,
                    () -> HarvestOptions.parse(new String[] {"--repo", "o/r", "--data-dir", "d", "--max-runs", bad}));
        }
        assertThrows(IllegalArgumentException.class,
                () -> HarvestOptions.parse(new String[] {"--repo", "o/r", "--data-dir", "d", "--max-rate-wait-minutes", "121"}));
    }

    @Test
    void rejectsUnknownMissingAndDuplicateOptionsWithoutEchoingValues() {
        String secretLooking = "not-a-real-value-12345";
        String unknown = message("--repo", "o/r", "--data-dir", "d", "--token", secretLooking);
        assertTrue(unknown.contains("--token"));
        assertFalse(unknown.contains(secretLooking));
        assertTrue(message("--repo").contains("Missing value"));
        assertTrue(message("--repo", "o/r", "--repo", "o/s", "--data-dir", "d").contains("twice"));
    }

    @Test
    void validatesTheTokenEnvironmentVariableName() {
        assertThrows(IllegalArgumentException.class,
                () -> HarvestOptions.parse(new String[] {"--repo", "o/r", "--data-dir", "d", "--token-env", "has space"}));
        assertThrows(IllegalArgumentException.class,
                () -> HarvestOptions.parse(new String[] {"--repo", "o/r", "--data-dir", "d", "--token-env", "1BAD"}));
    }
}