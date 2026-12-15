package io.github.svikhyatha.redtrace.githubclient;

/**
 * The request cap was reached. Deliberately not a GitHubApiException, so RetryingRequester never retries it.
 */
public final class RequestBudgetExceededException extends RuntimeException {

    private final int maxRequests;

    public RequestBudgetExceededException(int maxRequests) {
        super("Request budget of " + maxRequests + " requests is exhausted");
        this.maxRequests = maxRequests;
    }

    public int maxRequests() {
        return maxRequests;
    }
}