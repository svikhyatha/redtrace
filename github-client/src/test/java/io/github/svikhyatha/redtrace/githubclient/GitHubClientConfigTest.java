package io.github.svikhyatha.redtrace.githubclient;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class GitHubClientConfigTest {

    private static GitHubClientConfig config(String base) {
        return new GitHubClientConfig(
                URI.create(base), "2022-11-28", "redtrace-test/0", Optional::empty, Duration.ofSeconds(5));
    }

    @Test
    void rejectsPlainHttpForNonLoopbackHostsAndUnsafeBaseUrls() {
        assertThrows(IllegalArgumentException.class, () -> config("http://example.com"));
        assertThrows(IllegalArgumentException.class, () -> config("https://user:pass@api.github.com"));
        assertThrows(IllegalArgumentException.class, () -> config("https://api.github.com?x=1"));
        assertThrows(IllegalArgumentException.class, () -> config("/relative"));
    }

    @Test
    void acceptsHttpsAndLoopbackHttp() {
        assertDoesNotThrow(() -> config("https://api.github.com"));
        assertDoesNotThrow(() -> config("http://127.0.0.1:8080"));
        assertDoesNotThrow(() -> config("http://localhost:8080"));
    }

    @Test
    void toStringHidesTokenAndNeverCallsTheSupplier() {
        GitHubClientConfig config = new GitHubClientConfig(
                URI.create("https://api.github.com"),
                "2022-11-28",
                "redtrace-test/0",
                () -> {
                    throw new AssertionError("toString must not call the token supplier");
                },
                Duration.ofSeconds(5));
        String text = config.toString();
        assertTrue(text.contains("api.github.com"));
        assertTrue(text.contains("<hidden>"));
        assertFalse(text.contains("Bearer"));
    }
}