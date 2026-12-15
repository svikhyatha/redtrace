package io.github.svikhyatha.redtrace.githubclient;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Counts every request that reaches the delegate (failed ones included) and refuses to go past a cap.
 * Place it directly around the HTTP client so retries are counted too.
 */
public final class BudgetedRequester implements GitHubRequester {

    private final GitHubRequester delegate;
    private final int maxRequests;
    private final AtomicInteger used = new AtomicInteger();

    public BudgetedRequester(GitHubRequester delegate, int maxRequests) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        if (maxRequests < 1) {
            throw new IllegalArgumentException("maxRequests must be at least 1");
        }
        this.maxRequests = maxRequests;
    }

    @Override
    public GitHubResponse get(String pathAndQuery) {
        int current;
        do {
            current = used.get();
            if (current >= maxRequests) {
                throw new RequestBudgetExceededException(maxRequests);
            }
        } while (!used.compareAndSet(current, current + 1));
        return delegate.get(pathAndQuery);
    }

    /** Requests made so far (the number that reached the delegate). */
    public int count() {
        return used.get();
    }

    public int remaining() {
        return maxRequests - used.get();
    }
}