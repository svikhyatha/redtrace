package io.github.svikhyatha.redtrace.githubclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class BudgetedRequesterTest {

    @Test
    void countsEveryCallIncludingFailures() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester(
                new GitHubApiException.Transient("HTTP 503 from test", 503), TestSupport.ok());
        BudgetedRequester budgeted = new BudgetedRequester(script, 5);
        assertThrows(GitHubApiException.Transient.class, () -> budgeted.get("/a"));
        budgeted.get("/b");
        assertEquals(2, budgeted.count());
        assertEquals(3, budgeted.remaining());
    }

    @Test
    void refusesTheRequestThatWouldExceedTheCap() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester(TestSupport.ok(), TestSupport.ok());
        BudgetedRequester budgeted = new BudgetedRequester(script, 2);
        budgeted.get("/a");
        budgeted.get("/b");
        RequestBudgetExceededException error =
                assertThrows(RequestBudgetExceededException.class, () -> budgeted.get("/c"));
        assertEquals(2, error.maxRequests());
        assertEquals(2, script.calls());
        assertEquals(2, budgeted.count());
        assertEquals(0, budgeted.remaining());
    }

    @Test
    void retryingRequesterNeverRetriesAnExhaustedBudget() {
        AtomicInteger delegateCalls = new AtomicInteger();
        GitHubRequester failing = path -> {
            delegateCalls.incrementAndGet();
            throw new GitHubApiException.Transient("HTTP 503 from test", 503);
        };
        BudgetedRequester budgeted = new BudgetedRequester(failing, 2);
        List<Duration> sleeps = new ArrayList<>();
        RetryPolicy policy = new RetryPolicy(
                5, Duration.ofMillis(100), Duration.ofSeconds(1), Duration.ofSeconds(60),
                Duration.ofMinutes(10), Duration.ofSeconds(1));
        Clock clock = Clock.fixed(Instant.parse("2026-12-15T00:00:00Z"), ZoneOffset.UTC);
        RetryingRequester retrying = new RetryingRequester(budgeted, policy, clock, sleeps::add, () -> 1.0);
        assertThrows(RequestBudgetExceededException.class, () -> retrying.get("/x"));
        assertEquals(2, delegateCalls.get());
        assertEquals(2, sleeps.size());
    }

    @Test
    void rejectsANonPositiveBudget() {
        TestSupport.ScriptedRequester script = new TestSupport.ScriptedRequester();
        assertThrows(IllegalArgumentException.class, () -> new BudgetedRequester(script, 0));
        assertThrows(IllegalArgumentException.class, () -> new BudgetedRequester(script, -3));
    }
}