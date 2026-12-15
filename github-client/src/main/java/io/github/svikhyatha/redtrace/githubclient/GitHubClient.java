package io.github.svikhyatha.redtrace.githubclient;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal GitHub REST client: one GET at a time, no redirects, no retries (added in later tasks).
 * The token is sent only to the configured host.
 */
public final class GitHubClient {

    private final GitHubClientConfig config;
    private final HttpClient http;

    public GitHubClient(GitHubClientConfig config) {
        this(config, defaultHttpClient(Objects.requireNonNull(config, "config")));
    }

    GitHubClient(GitHubClientConfig config, HttpClient http) {
        this.config = Objects.requireNonNull(config, "config");
        this.http = Objects.requireNonNull(http, "http");
        if (http.followRedirects() != HttpClient.Redirect.NEVER) {
            throw new IllegalArgumentException("HttpClient must not follow redirects (a redirect could forward the token)");
        }
    }

    private static HttpClient defaultHttpClient(GitHubClientConfig config) {
        return HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(config.requestTimeout())
                .build();
    }

    /**
     * Sends GET {@code pathAndQuery} (must start with a single slash). Returns 2xx and 3xx responses;
     * throws {@link GitHubApiException} for everything else.
     */
    public GitHubResponse get(String pathAndQuery) {
        URI uri = resolve(pathAndQuery);
        String where = SafeUris.describe(uri);

        HttpRequest.Builder request = HttpRequest.newBuilder(uri)
                .GET()
                .timeout(config.requestTimeout())
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", config.apiVersion())
                .header("User-Agent", config.userAgent());
        Optional<String> token = Objects.requireNonNull(config.tokenSupplier().get(), "token supplier returned null");
        token.ifPresent(value -> request.header("Authorization", "Bearer " + value));

        HttpResponse<String> response;
        try {
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new GitHubApiException.Transient(
                    "I/O failure (" + e.getClass().getSimpleName() + ") calling " + where, 0);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GitHubApiException.Transient("Interrupted while calling " + where, 0);
        }
        return interpret(where, response);
    }

    private URI resolve(String pathAndQuery) {
        if (pathAndQuery == null
                || !pathAndQuery.startsWith("/")
                || pathAndQuery.startsWith("//")
                || pathAndQuery.indexOf('\\') >= 0) {
            throw new IllegalArgumentException("Request path must start with a single '/' and must not be an absolute URL");
        }
        URI configured = config.baseUrl();
        String base = configured.toString();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        URI uri;
        try {
            uri = URI.create(base + pathAndQuery);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Request path is not a valid URI path");
        }
        if (!Objects.equals(uri.getScheme(), configured.getScheme())
                || !Objects.equals(uri.getHost(), configured.getHost())
                || uri.getPort() != configured.getPort()) {
            throw new IllegalArgumentException("Request path must stay on the configured host");
        }
        return uri;
    }

    private static GitHubResponse interpret(String where, HttpResponse<String> response) {
        int status = response.statusCode();
        HttpHeaders headers = response.headers();
        String body = response.body() == null ? "" : response.body();
        Optional<RateLimit> rateLimit = RateLimit.parse(headers);

        if (status >= 200 && status < 400) {
            return new GitHubResponse(status, body, rateLimit, headers.firstValue("link"), parseLocation(headers));
        }

        String message = "HTTP " + status + " from " + where;
        if (status == 404 || status == 410) {
            throw new GitHubApiException.NotFound(message, status);
        }
        if (status == 429 || (status == 403 && looksRateLimited(body, headers, rateLimit))) {
            throw new GitHubApiException.RateLimited(
                    message,
                    status,
                    rateLimit.map(RateLimit::resetAt).orElse(null),
                    parseRetryAfter(headers).orElse(null));
        }
        if (status >= 500) {
            throw new GitHubApiException.Transient(message, status);
        }
        throw new GitHubApiException.Client(message + errorDetail(body), status);
    }

    /** GitHub's own error text from the JSON "message" field, cleaned and capped. Never the whole body. */
    private static final Pattern ERROR_MESSAGE = Pattern.compile("\"message\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.){0,300})");

    private static String errorDetail(String body) {
        Matcher matcher = ERROR_MESSAGE.matcher(body);
        if (!matcher.find()) {
            return "";
        }
        String text = matcher.group(1)
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
                .replace("\\n", " ")
                .replace("\\r", " ")
                .replace("\\t", " ");
        StringBuilder clean = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x20 && c != 0x7f) {
                clean.append(c);
            }
        }
        String result = clean.toString().strip();
        if (result.length() > 200) {
            result = result.substring(0, 200) + "...";
        }
        return result.isEmpty() ? "" : ": " + result;
    }

    private static boolean looksRateLimited(String body, HttpHeaders headers, Optional<RateLimit> rateLimit) {
        boolean exhausted = rateLimit.map(limit -> limit.remaining() == 0).orElse(false);
        boolean hasRetryAfter = headers.firstValue("retry-after").isPresent();
        return exhausted || hasRetryAfter || body.toLowerCase(Locale.ROOT).contains("rate limit");
    }

    /** Only the delta-seconds form is parsed; the HTTP-date form is ignored (verify in the pilot). */
    private static Optional<Duration> parseRetryAfter(HttpHeaders headers) {
        return headers.firstValue("retry-after").flatMap(value -> {
            try {
                long seconds = Long.parseLong(value.trim());
                return seconds >= 0 ? Optional.of(Duration.ofSeconds(seconds)) : Optional.empty();
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        });
    }

    private static Optional<URI> parseLocation(HttpHeaders headers) {
        return headers.firstValue("location").flatMap(value -> {
            try {
                return Optional.of(URI.create(value));
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        });
    }
}