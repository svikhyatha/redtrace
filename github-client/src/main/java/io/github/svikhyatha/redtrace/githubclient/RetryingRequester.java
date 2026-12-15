package io.github.svikhyatha.redtrace.githubclient;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleSupplier;

/**
 * Retries GET requests (which are idempotent). Transient failures use exponential backoff with jitter.
 * Rate limits wait for Retry-After, else until the reset time plus a margin, else a default wait.
 * NotFound and Client errors are never retried, and unexpected exceptions propagate unchanged.
 * Every call, including the first, counts toward maxAttempts. A {@link WaitListener} is told about
 * each pause before it happens.
 */
public final class RetryingRequester implements GitHubRequester {

    private final GitHubRequester delegate;
    private final RetryPolicy policy;
    private final Clock clock;
    private final Sleeper sleeper;
    private final DoubleSupplier random;
    private final WaitListener listener;

    public RetryingRequester(GitHubRequester delegate, RetryPolicy policy) {
        this(delegate, policy, WaitListener.NONE);
    }

    public RetryingRequester(GitHubRequester delegate, RetryPolicy policy, WaitListener listener) {
        this(delegate, policy, Clock.systemUTC(), Sleeper.SYSTEM, () -> ThreadLocalRandom.current().nextDouble(), listener);
    }

    public RetryingRequester(
            GitHubRequester delegate, RetryPolicy policy, Clock clock, Sleeper sleeper, DoubleSupplier random) {
        this(delegate, policy, clock, sleeper, random, WaitListener.NONE);
    }

    public RetryingRequester(
            GitHubRequester delegate,
            RetryPolicy policy,
            Clock clock,
            Sleeper sleeper,
            DoubleSupplier random,
            WaitListener listener) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.policy = Objects.requireNonNull(policy, "policy");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.sleeper = Objects.requireNonNull(sleeper, "sleeper");
        this.random = Objects.requireNonNull(random, "random");
        this.listener = Objects.requireNonNull(listener, "listener");
    }

    @Override
    public GitHubResponse get(String pathAndQuery) {
        for (int attempt = 1; ; attempt++) {
            try {
                return delegate.get(pathAndQuery);
            } catch (GitHubApiException.NotFound | GitHubApiException.Client e) {
                throw e;
            } catch (GitHubApiException.Transient e) {
                if (attempt >= policy.maxAttempts()) {
                    throw e;
                }
                Duration wait = policy.backoff(attempt, random.getAsDouble());
                listener.onWait(new WaitEvent(WaitEvent.Reason.RETRY_TRANSIENT, attempt, wait, pathAndQuery));
                pause(wait);
            } catch (GitHubApiException.RateLimited e) {
                if (attempt >= policy.maxAttempts()) {
                    throw e;
                }
                Duration wait = rateLimitWait(e);
                if (wait.compareTo(policy.maxRateLimitWait()) > 0) {
                    throw e;
                }
                listener.onWait(new WaitEvent(WaitEvent.Reason.RETRY_RATE_LIMITED, attempt, wait, pathAndQuery));
                pause(wait);
            }
        }
    }

    private Duration rateLimitWait(GitHubApiException.RateLimited error) {
        Duration wait;
        if (error.retryAfter().isPresent()) {
            wait = error.retryAfter().get();
        } else if (error.resetAt().isPresent()) {
            Duration untilReset = Duration.between(clock.instant(), error.resetAt().get());
            wait = untilReset.isNegative() ? Duration.ZERO : untilReset;
        } else {
            return policy.defaultRateLimitWait();
        }
        return wait.plus(policy.rateLimitMargin());
    }

    private void pause(Duration duration) {
        try {
            sleeper.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GitHubApiException.Transient("Interrupted while waiting to retry", 0);
        }
    }
}