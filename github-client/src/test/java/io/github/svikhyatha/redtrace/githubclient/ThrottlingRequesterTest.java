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
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ThrottlingRequesterTest {

    private static final Instant NOW = Instant.parse("2026-12-15T00:00:00Z");

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final List<Duration> sleeps = new ArrayList<>();
    private final List<WaitEvent> events = new ArrayList<>();

    private ThrottlingRequester throttle(GitHubRequester delegate, int reserve, Duration maxWait) {
        return new ThrottlingRequester(delegate, reserve, Duration.ofSeconds(1), maxWait, clock, sleeps::add, events::add);
    }

    private ThrottlingRequester throttle(GitHubRequester delegate) {
        return throttle(delegate, 5, Duration.ofMinutes(10));
    }

    @Test
    void passesThroughWhenNothingIsKnown() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester(TestSupport.ok(), TestSupport.ok());
        ThrottlingRequester requester = throttle(script);
        requester.get("/a");
        requester.get("/b");
        assertTrue(sleeps.isEmpty());
        assertEquals(2, script.calls());
    }

    @Test
    void doesNotWaitWhileRemainingIsAboveTheReserve() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester(
                TestSupport.okWithRateLimit("core", 60, 50, NOW.plusSeconds(120)), TestSupport.ok());
        ThrottlingRequester requester = throttle(script);
        requester.get("/a");
        requester.get("/b");
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void waitsUntilResetWhenAtTheReserveAndThenForgetsTheLimit() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester(
                TestSupport.okWithRateLimit("core", 60, 5, NOW.plusSeconds(120)),
                TestSupport.ok(),
                TestSupport.ok());
        ThrottlingRequester requester = throttle(script);
        requester.get("/a");
        requester.get("/b");
        requester.get("/c");
        assertEquals(List.of(Duration.ofSeconds(121)), sleeps);
        assertEquals(3, script.calls());
    }

    @Test
    void doesNotWaitWhenTheResetHasAlreadyPassed() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester(
                TestSupport.okWithRateLimit("core", 60, 0, NOW.minusSeconds(10)), TestSupport.ok());
        ThrottlingRequester requester = throttle(script);
        requester.get("/a");
        requester.get("/b");
        assertTrue(sleeps.isEmpty());
        assertEquals(2, script.calls());
    }

    @Test
    void failsWithoutCallingGitHubWhenTheResetIsTooFarAway() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester(
                TestSupport.okWithRateLimit("core", 60, 0, NOW.plusSeconds(3600)), TestSupport.ok());
        ThrottlingRequester requester = throttle(script, 5, Duration.ofMinutes(10));
        requester.get("/a");
        GitHubApiException.RateLimited error =
                assertThrows(GitHubApiException.RateLimited.class, () -> requester.get("/b"));
        assertEquals(Optional.of(NOW.plusSeconds(3600)), error.resetAt());
        assertEquals(1, script.calls());
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void searchAndCoreBucketsAreIndependent() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester(
                TestSupport.okWithRateLimit("core", 60, 0, NOW.plusSeconds(60)),
                TestSupport.okWithRateLimit("search", 10, 1, NOW.plusSeconds(30)),
                TestSupport.ok(),
                TestSupport.ok());
        ThrottlingRequester requester = throttle(script);
        requester.get("/repos/x");
        requester.get("/search/repositories?q=a");
        requester.get("/search/repositories?q=b");
        requester.get("/repos/y");
        assertEquals(List.of(Duration.ofSeconds(31), Duration.ofSeconds(61)), sleeps);
    }

    @Test
    void reportsTheThrottleWithAQueryFreePath() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester(
                TestSupport.okWithRateLimit("core", 60, 0, NOW.plusSeconds(120)), TestSupport.ok());
        ThrottlingRequester requester = throttle(script);
        requester.get("/repos/x");
        requester.get("/repos/x/actions/runs?created=%3E2026&per_page=100");
        assertEquals(1, events.size());
        assertEquals(WaitEvent.Reason.THROTTLE, events.get(0).reason());
        assertEquals(0, events.get(0).attempt());
        assertEquals(Duration.ofSeconds(121), events.get(0).delay());
        assertEquals("/repos/x/actions/runs", events.get(0).path());
    }

    @Test
    void rejectsInvalidSettings() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester();
        Duration one = Duration.ofSeconds(1);
        assertThrows(IllegalArgumentException.class, () -> new ThrottlingRequester(script, -1, one, one));
        assertThrows(IllegalArgumentException.class, () -> new ThrottlingRequester(script, 1, Duration.ofSeconds(-1), one));
        assertThrows(IllegalArgumentException.class, () -> new ThrottlingRequester(script, 1, one, Duration.ofSeconds(-1)));
    }
}