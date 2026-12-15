package io.github.svikhyatha.redtrace.githubclient;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/** Shared fakes for tests. */
final class TestSupport {

    private TestSupport() {
    }

    static GitHubResponse ok() {
        return new GitHubResponse(200, "{}", Optional.empty(), Optional.empty(), Optional.empty());
    }

    static GitHubResponse okWithRateLimit(String resource, int limit, int remaining, Instant resetAt) {
        RateLimit rateLimit = new RateLimit(limit, remaining, limit - remaining, resetAt, resource);
        return new GitHubResponse(200, "{}", Optional.of(rateLimit), Optional.empty(), Optional.empty());
    }

    /** Returns scripted responses (or throws scripted exceptions) in order and records every path. */
    static final class ScriptedRequester implements GitHubRequester {
        private final Deque<Object> outcomes = new ArrayDeque<>();
        final List<String> paths = new ArrayList<>();

        ScriptedRequester(Object... scripted) {
            Collections.addAll(outcomes, scripted);
        }

        int calls() {
            return paths.size();
        }

        @Override
        public GitHubResponse get(String pathAndQuery) {
            paths.add(pathAndQuery);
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
}