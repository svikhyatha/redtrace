package io.github.svikhyatha.redtrace.githubclient;

import java.net.URI;
import java.util.Objects;
import java.util.Optional;

/**
 * A successful (2xx) or redirect (3xx) response. The redirect location can be a signed,
 * temporary URL: it is never included in toString() and must not be logged.
 */
public record GitHubResponse(
        int status,
        String body,
        Optional<RateLimit> rateLimit,
        Optional<String> link,
        Optional<URI> location) {

    public GitHubResponse {
        Objects.requireNonNull(body, "body");
        Objects.requireNonNull(rateLimit, "rateLimit");
        Objects.requireNonNull(link, "link");
        Objects.requireNonNull(location, "location");
    }

    @Override
    public String toString() {
        return "GitHubResponse[status=" + status
                + ", bodyChars=" + body.length()
                + ", rateLimit=" + rateLimit
                + ", hasLink=" + link.isPresent()
                + ", location=" + (location.isPresent() ? "<redacted>" : "none") + "]";
    }
}