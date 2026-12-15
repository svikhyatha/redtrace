package io.github.svikhyatha.redtrace.githubclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.function.DoubleSupplier;
import org.junit.jupiter.api.Test;

class RetryingRequesterTest {

    private static final Instant NOW = Instant.parse("2026-12-15T00:00:00Z");

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final List<Duration> sleeps = new ArrayList<>();
    private final Sleeper sleeper = sleeps::add;

    private static final class Script implements GitHubRequester {
        private final Deque<Object> outcomes = new ArrayDeque<>();
        int calls;

        Script(Object... scripted) {
            Collections.addAll(outcomes, scripted);
        }

        @Override
        public GitHubResponse get(String pathAndQuery) {
            calls++;
            Object next = outcomes.poll();
            if (next == null) {
                throw new AssertionError("no more scripted outcomes");
            }
            if (next instanceof RuntimeException error) {
                throw error;
            }
            return (GitHubResponse) next;
        }
    }

    private static GitHubResponse ok() {
        return new GitHubResponse(200, "{}", Optional.empty(), Optional.empty(), Optional.empty());
    }

    private static GitHubApiException.Transient transientError() {
        return new GitHubApiException.Transient("HTTP 503 from test", 503);
    }

    private static RetryPolicy policy(int maxAttempts) {
        return new RetryPolicy(
                maxAttempts,
                Duration.ofMillis(100),
                Duration.ofSeconds(1),
                Duration.ofSeconds(60),
                Duration.ofMinutes(10),
                Duration.ofSeconds(1));
    }

    private RetryingRequester retrying(GitHubRequester delegate, int maxAttempts, DoubleSupplier random) {
        return new RetryingRequester(delegate, policy(maxAttempts), clock, sleeper, random);
    }

    private RetryingRequester retrying(GitHubRequester delegate) {
        return retrying(delegate, 5, () -> 1.0);
    }

    @Test
    void successOnFirstTryNeverSleeps() {
        Script script = new Script(ok());
        assertEquals(200, retrying(script).get("/x").status());
        assertEquals(1, script.calls);
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void transientFailureIsRetried() {
        Script script = new Script(transientError(), ok());
        assertEquals(200, retrying(script).get("/x").status());
        assertEquals(2, script.calls);
        assertEquals(List.of(Duration.ofMillis(100)), sleeps);
    }

    @Test
    void backoffDoublesAndIsCapped() {
        Script script = new Script(
                transientError(), transientError(), transientError(),
                transientError(), transientError(), transientError(), ok());
        retrying(script, 7, () -> 1.0).get("/x");
        assertEquals(
                List.of(
                        Duration.ofMillis(100), Duration.ofMillis(200), Duration.ofMillis(400),
                        Duration.ofMillis(800), Duration.ofMillis(1000), Duration.ofMillis(1000)),
                sleeps);
    }

    @Test
    void jitterScalesTheDelay() {
        Script script = new Script(transientError(), ok());
        retrying(script, 5, () -> 0.0).get("/x");
        assertEquals(List.of(Duration.ofMillis(50)), sleeps);
    }

    @Test
    void givesUpAfterMaxAttemptsAndRethrowsTheLastError() {
        Script script = new Script(transientError(), transientError(), transientError());
        assertThrows(GitHubApiException.Transient.class, () -> retrying(script, 3, () -> 1.0).get("/x"));
        assertEquals(3, script.calls);
        assertEquals(2, sleeps.size());
    }

    @Test
    void notFoundIsNeverRetried() {
        Script script = new Script(new GitHubApiException.NotFound("HTTP 404 from test", 404));
        assertThrows(GitHubApiException.NotFound.class, () -> retrying(script).get("/x"));
        assertEquals(1, script.calls);
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void clientErrorIsNeverRetried() {
        Script script = new Script(new GitHubApiException.Client("HTTP 422 from test", 422));
        assertThrows(GitHubApiException.Client.class, () -> retrying(script).get("/x"));
        assertEquals(1, script.calls);
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void rateLimitWaitsForRetryAfterPlusMargin() {
        Script script = new Script(
                new GitHubApiException.RateLimited("limited", 429, null, Duration.ofSeconds(30)), ok());
        retrying(script).get("/x");
        assertEquals(List.of(Duration.ofSeconds(31)), sleeps);
    }

    @Test
    void rateLimitWaitsUntilResetPlusMargin() {
        Script script = new Script(
                new GitHubApiException.RateLimited("limited", 403, NOW.plusSeconds(120), null), ok());
        retrying(script).get("/x");
        assertEquals(List.of(Duration.ofSeconds(121)), sleeps);
    }

    @Test
    void retryAfterWinsOverResetTime() {
        Script script = new Script(
                new GitHubApiException.RateLimited("limited", 403, NOW.plusSeconds(500), Duration.ofSeconds(10)), ok());
        retrying(script).get("/x");
        assertEquals(List.of(Duration.ofSeconds(11)), sleeps);
    }

    @Test
    void resetTimeInThePastWaitsOnlyTheMargin() {
        Script script = new Script(
                new GitHubApiException.RateLimited("limited", 403, NOW.minusSeconds(50), null), ok());
        retrying(script).get("/x");
        assertEquals(List.of(Duration.ofSeconds(1)), sleeps);
    }

    @Test
    void rateLimitWithoutInformationUsesTheDefaultWait() {
        Script script = new Script(new GitHubApiException.RateLimited("limited", 429, null, null), ok());
        retrying(script).get("/x");
        assertEquals(List.of(Duration.ofSeconds(60)), sleeps);
    }

    @Test
    void waitLongerThanTheMaximumIsNotSleptAndTheErrorIsThrown() {
        GitHubApiException.RateLimited limited =
                new GitHubApiException.RateLimited("limited", 403, NOW.plusSeconds(3600), null);
        Script script = new Script(limited);
        GitHubApiException.RateLimited thrown =
                assertThrows(GitHubApiException.RateLimited.class, () -> retrying(script).get("/x"));
        assertSame(limited, thrown);
        assertEquals(1, script.calls);
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void interruptedSleepRestoresTheFlagAndFails() {
        Script script = new Script(transientError(), ok());
        Sleeper interrupting = duration -> {
            throw new InterruptedException();
        };
        RetryingRequester requester = new RetryingRequester(script, policy(5), clock, interrupting, () -> 1.0);
        try {
            assertThrows(GitHubApiException.Transient.class, () -> requester.get("/x"));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void unexpectedExceptionsPropagateWithoutRetry() {
        Script script = new Script(new IllegalArgumentException("bad path"));
        assertThrows(IllegalArgumentException.class, () -> retrying(script).get("/x"));
        assertEquals(1, script.calls);
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void policyRejectsInvalidValues() {
        Duration one = Duration.ofSeconds(1);
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(0, one, one, one, one, one));
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(3, Duration.ZERO, one, one, one, one));
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(3, one, Duration.ofMillis(10), one, one, one));
        assertThrows(IllegalArgumentException.class, () -> new RetryPolicy(3, one, one, one, one, Duration.ofSeconds(-1)));
    }
}