package io.github.svikhyatha.redtrace.githubclient;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Settings for {@link GitHubClient}. The token is supplied lazily and is never printed.
 */
public record GitHubClientConfig(
        URI baseUrl,
        String apiVersion,
        String userAgent,
        Supplier<Optional<String>> tokenSupplier,
        Duration requestTimeout) {

    /** Default API version header value. See docs/DECISIONS.md D-023. */
    public static final String DEFAULT_API_VERSION = "2022-11-28";

    public static final URI PUBLIC_API = URI.create("https://api.github.com");

    public GitHubClientConfig {
        Objects.requireNonNull(baseUrl, "baseUrl");
        Objects.requireNonNull(apiVersion, "apiVersion");
        Objects.requireNonNull(userAgent, "userAgent");
        Objects.requireNonNull(tokenSupplier, "tokenSupplier");
        Objects.requireNonNull(requestTimeout, "requestTimeout");
        if (!baseUrl.isAbsolute() || baseUrl.getHost() == null) {
            throw new IllegalArgumentException("baseUrl must be an absolute URL with a host");
        }
        if (baseUrl.getRawUserInfo() != null || baseUrl.getRawQuery() != null || baseUrl.getRawFragment() != null) {
            throw new IllegalArgumentException("baseUrl must not contain user info, a query or a fragment");
        }
        boolean https = "https".equalsIgnoreCase(baseUrl.getScheme());
        boolean loopbackHttp = "http".equalsIgnoreCase(baseUrl.getScheme()) && isLoopbackHost(baseUrl.getHost());
        if (!https && !loopbackHttp) {
            throw new IllegalArgumentException("baseUrl must use https (http is allowed only for loopback hosts)");
        }
        if (apiVersion.isBlank() || userAgent.isBlank()) {
            throw new IllegalArgumentException("apiVersion and userAgent must not be blank");
        }
        if (requestTimeout.isZero() || requestTimeout.isNegative()) {
            throw new IllegalArgumentException("requestTimeout must be positive");
        }
    }

    public static GitHubClientConfig publicApi(String userAgent, Supplier<Optional<String>> tokenSupplier) {
        return new GitHubClientConfig(PUBLIC_API, DEFAULT_API_VERSION, userAgent, tokenSupplier, Duration.ofSeconds(30));
    }

    private static boolean isLoopbackHost(String host) {
        return host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1") || host.equals("[::1]");
    }

    /** Never calls the token supplier and never prints a token. */
    @Override
    public String toString() {
        return "GitHubClientConfig[baseUrl=" + SafeUris.describe(baseUrl)
                + ", apiVersion=" + apiVersion
                + ", userAgent=" + userAgent
                + ", token=<hidden>"
                + ", requestTimeout=" + requestTimeout + "]";
    }
}