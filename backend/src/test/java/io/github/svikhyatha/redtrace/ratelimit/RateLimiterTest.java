package io.github.svikhyatha.redtrace.ratelimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

class RateLimiterTest {
    static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-23T10:00:10Z");

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final TestClock clock = new TestClock();

    @Test
    void eachClientHasItsOwnLimitUntilTheMinuteEnds() {
        RateLimiter limiter = new RateLimiter(2, 100, clock);
        assertTrue(limiter.allow("a"));
        assertTrue(limiter.allow("a"));
        assertFalse(limiter.allow("a"));
        assertTrue(limiter.allow("b"));
        assertEquals(50, limiter.secondsLeft());
        clock.now = Instant.parse("2026-12-23T10:01:00Z");
        assertTrue(limiter.allow("a"));
    }

    @Test
    void theTotalLimitHoldsAcrossClients() {
        RateLimiter limiter = new RateLimiter(10, 3, clock);
        assertTrue(limiter.allow("a"));
        assertTrue(limiter.allow("b"));
        assertTrue(limiter.allow("c"));
        assertFalse(limiter.allow("d"));
    }

    @Test
    void pastTheTrackedAddressesNewOnesShareOneCount() {
        RateLimiter limiter = new RateLimiter(1, Integer.MAX_VALUE, clock);
        for (int i = 0; i < RateLimiter.MAX_CLIENTS; i++) {
            assertTrue(limiter.allow("10.0." + i));
        }
        assertTrue(limiter.allow("new-1"));
        assertFalse(limiter.allow("new-2"));
        assertFalse(limiter.allow("10.0.1"));
    }

    @RestController
    static class Echo {
        @PostMapping("/analyses")
        String post() {
            return "ok";
        }

        @GetMapping("/analyses")
        String list() {
            return "[]";
        }
    }

    @Test
    void onlyPostAnalysesIsLimitedAndARefusalSays429WithRetryAfter() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new Echo())
                .addFilters(new RateLimitFilter(new RateLimiter(1, 100, clock))).build();
        assertEquals(200, mvc.perform(post("/analyses")).andReturn().getResponse().getStatus());
        MvcResult refused = mvc.perform(post("/analyses")).andReturn();
        assertEquals(429, refused.getResponse().getStatus());
        assertEquals("50", refused.getResponse().getHeader("Retry-After"));
        assertTrue(refused.getResponse().getContentAsString().contains("Too many analyses"));
        assertEquals(200, mvc.perform(get("/analyses")).andReturn().getResponse().getStatus());
    }
}
