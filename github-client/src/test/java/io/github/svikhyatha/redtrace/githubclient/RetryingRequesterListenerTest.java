package io.github.svikhyatha.redtrace.githubclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RetryingRequesterListenerTest {

    private static final Instant NOW = Instant.parse("2026-12-15T00:00:00Z");

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final List<Duration> sleeps = new ArrayList<>();
    private final List<WaitEvent> events = new ArrayList<>();

    private static RetryPolicy policy() {
        return new RetryPolicy(
                5,
                Duration.ofMillis(100),
                Duration.ofSeconds(1),
                Duration.ofSeconds(60),
                Duration.ofMinutes(10),
                Duration.ofSeconds(1));
    }

    private RetryingRequester retrying(GitHubRequester delegate) {
        return new RetryingRequester(delegate, policy(), clock, sleeps::add, () -> 1.0, events::add);
    }

    @Test
    void transientRetryReportsTheWaitBeforeSleeping() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester(
                new GitHubApiException.Transient("HTTP 503 from test", 503), TestSupport.ok());
        retrying(script).get("/repos/o/r/actions/runs?token=SECRET&page=1");
        assertEquals(1, events.size());
        WaitEvent event = events.get(0);
        assertEquals(WaitEvent.Reason.RETRY_TRANSIENT, event.reason());
        assertEquals(1, event.attempt());
        assertEquals(Duration.ofMillis(100), event.delay());
        assertEquals("/repos/o/r/actions/runs", event.path());
        assertEquals(List.of(Duration.ofMillis(100)), sleeps);
    }

    @Test
    void rateLimitRetryReportsTheWait() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester(
                new GitHubApiException.RateLimited("limited", 429, null, Duration.ofSeconds(30)), TestSupport.ok());
        retrying(script).get("/x");
        assertEquals(1, events.size());
        assertEquals(WaitEvent.Reason.RETRY_RATE_LIMITED, events.get(0).reason());
        assertEquals(Duration.ofSeconds(31), events.get(0).delay());
    }

    @Test
    void successReportsNothing() {
        retrying(new TestSupport.ScriptedRequester(TestSupport.ok())).get("/x");
        assertTrue(events.isEmpty());
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void listenerFailurePropagatesAndNothingIsSlept() {
        WaitListener failing = event -> {
            throw new IllegalStateException("listener failed");
        };
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester(
                new GitHubApiException.Transient("HTTP 503 from test", 503), TestSupport.ok());
        RetryingRequester requester = new RetryingRequester(script, policy(), clock, sleeps::add, () -> 1.0, failing);
        assertThrows(IllegalStateException.class, () -> requester.get("/x"));
        assertTrue(sleeps.isEmpty());
    }
}