package io.github.svikhyatha.redtrace.githubclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GitHubClientTest {

    private record Recorded(String method, String target, Map<String, List<String>> headers) {
        String header(String name) {
            List<String> values = headers.get(name.toLowerCase(Locale.ROOT));
            return values == null || values.isEmpty() ? null : values.get(0);
        }
    }

    private HttpServer server;
    private final List<Recorded> requests = new CopyOnWriteArrayList<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private URI baseUrl() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    private void stub(String path, int status, String body, String... headerPairs) {
        server.createContext(path, exchange -> {
            Map<String, List<String>> seen = new HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> seen.put(name.toLowerCase(Locale.ROOT), List.copyOf(values)));
            requests.add(new Recorded(exchange.getRequestMethod(), exchange.getRequestURI().toString(), seen));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            for (int i = 0; i + 1 < headerPairs.length; i += 2) {
                exchange.getResponseHeaders().add(headerPairs[i], headerPairs[i + 1]);
            }
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            }
            exchange.close();
        });
    }

    private GitHubClient client(Optional<String> token) {
        return new GitHubClient(new GitHubClientConfig(
                baseUrl(), GitHubClientConfig.DEFAULT_API_VERSION, "redtrace-test/0", () -> token, Duration.ofSeconds(5)));
    }

    @Test
    void sendsRequiredHeadersAndNoAuthorizationWithoutToken() {
        stub("/rate_limit", 200, "{}");
        GitHubResponse response = client(Optional.empty()).get("/rate_limit");
        assertEquals(200, response.status());
        Recorded request = requests.get(0);
        assertEquals("GET", request.method());
        assertEquals("application/vnd.github+json", request.header("accept"));
        assertEquals(GitHubClientConfig.DEFAULT_API_VERSION, request.header("x-github-api-version"));
        assertEquals("redtrace-test/0", request.header("user-agent"));
        assertNull(request.header("authorization"));
    }

    @Test
    void sendsBearerTokenWhenConfigured() {
        String token = "test-secret-" + UUID.randomUUID();
        stub("/user", 200, "{}");
        client(Optional.of(token)).get("/user");
        assertEquals("Bearer " + token, requests.get(0).header("authorization"));
    }

    @Test
    void parsesRateLimitHeaders() {
        stub("/x", 200, "{}",
                "X-RateLimit-Limit", "60", "X-RateLimit-Remaining", "58",
                "X-RateLimit-Reset", "1800000000", "X-RateLimit-Resource", "core");
        RateLimit rateLimit = client(Optional.empty()).get("/x").rateLimit().orElseThrow();
        assertEquals(60, rateLimit.limit());
        assertEquals(58, rateLimit.remaining());
        assertEquals(2, rateLimit.used());
        assertEquals(Instant.ofEpochSecond(1_800_000_000L), rateLimit.resetAt());
        assertEquals("core", rateLimit.resource());
    }

    @Test
    void ignoresMalformedRateLimitHeaders() {
        stub("/x", 200, "{}",
                "X-RateLimit-Limit", "abc", "X-RateLimit-Remaining", "5",
                "X-RateLimit-Reset", "999999999999999999999");
        GitHubResponse response = client(Optional.empty()).get("/x");
        assertEquals(200, response.status());
        assertTrue(response.rateLimit().isEmpty());
    }

    @Test
    void notFoundAndGoneMapToNotFound() {
        stub("/a", 404, "{}");
        stub("/b", 410, "{}");
        GitHubClient client = client(Optional.empty());
        assertEquals(404, assertThrows(GitHubApiException.NotFound.class, () -> client.get("/a")).status());
        assertEquals(410, assertThrows(GitHubApiException.NotFound.class, () -> client.get("/b")).status());
    }

    @Test
    void forbiddenWithExhaustedQuotaIsRateLimited() {
        stub("/limited", 403, "{\"message\":\"API rate limit exceeded\"}",
                "X-RateLimit-Limit", "60", "X-RateLimit-Remaining", "0", "X-RateLimit-Reset", "1800000000");
        GitHubApiException.RateLimited error = assertThrows(
                GitHubApiException.RateLimited.class, () -> client(Optional.empty()).get("/limited"));
        assertEquals(403, error.status());
        assertEquals(Optional.of(Instant.ofEpochSecond(1_800_000_000L)), error.resetAt());
    }

    @Test
    void tooManyRequestsCarriesRetryAfter() {
        stub("/slow", 429, "{}", "Retry-After", "30");
        GitHubApiException.RateLimited error = assertThrows(
                GitHubApiException.RateLimited.class, () -> client(Optional.empty()).get("/slow"));
        assertEquals(Optional.of(Duration.ofSeconds(30)), error.retryAfter());
    }

    @Test
    void plainForbiddenIsClientError() {
        stub("/private", 403, "{\"message\":\"Forbidden\"}",
                "X-RateLimit-Limit", "60", "X-RateLimit-Remaining", "50", "X-RateLimit-Reset", "1800000000");
        assertThrows(GitHubApiException.Client.class, () -> client(Optional.empty()).get("/private"));
    }

    @Test
    void serverErrorsAreTransient() {
        stub("/e500", 500, "{}");
        stub("/e502", 502, "{}");
        GitHubClient client = client(Optional.empty());
        assertEquals(500, assertThrows(GitHubApiException.Transient.class, () -> client.get("/e500")).status());
        assertEquals(502, assertThrows(GitHubApiException.Transient.class, () -> client.get("/e502")).status());
    }

    @Test
    void unprocessableEntityIsClientError() {
        stub("/bad", 422, "{}");
        GitHubApiException.Client error = assertThrows(
                GitHubApiException.Client.class, () -> client(Optional.empty()).get("/bad"));
        assertEquals(422, error.status());
    }

    @Test
    void doesNotFollowRedirectsAndHidesLocation() {
        String signature = "SIGNED-" + UUID.randomUUID();
        stub("/blob", 200, "logdata");
        stub("/logs", 302, "", "Location", baseUrl() + "/blob?sig=" + signature);
        GitHubResponse response = client(Optional.empty()).get("/logs");
        assertEquals(302, response.status());
        assertTrue(response.location().isPresent());
        assertTrue(response.location().get().getRawQuery().contains(signature));
        assertFalse(response.toString().contains(signature));
        assertTrue(requests.stream().noneMatch(request -> request.target().startsWith("/blob")));
    }

    @Test
    void messagesNeverContainTokenOrQuery() {
        String token = "test-secret-" + UUID.randomUUID();
        String querySecret = "QUERY-" + UUID.randomUUID();
        stub("/missing", 404, "{}");
        GitHubClient client = client(Optional.of(token));
        GitHubApiException.NotFound error = assertThrows(
                GitHubApiException.NotFound.class, () -> client.get("/missing?marker=" + querySecret));
        assertFalse(error.getMessage().contains(token));
        assertFalse(error.getMessage().contains(querySecret));
        assertFalse(error.toString().contains(token));
        assertFalse(error.toString().contains(querySecret));
    }

    @Test
    void rejectsPathsThatCouldLeaveTheConfiguredHost() {
        stub("/ok", 200, "{}");
        GitHubClient client = client(Optional.of("test-secret-" + UUID.randomUUID()));
        for (String path : new String[] {"https://evil.example/x", "//evil.example/x", "no-leading-slash", "", "/a\\b"}) {
            assertThrows(IllegalArgumentException.class, () -> client.get(path), "path: " + path);
        }
        assertThrows(IllegalArgumentException.class, () -> client.get(null));
        assertTrue(requests.isEmpty());
    }

    @Test
    void ioFailureIsTransientWithoutUrlQuery() throws IOException {
        int port;
        try (ServerSocket socket = new ServerSocket(0, 0, InetAddress.getLoopbackAddress())) {
            port = socket.getLocalPort();
        }
        GitHubClient client = new GitHubClient(new GitHubClientConfig(
                URI.create("http://127.0.0.1:" + port),
                GitHubClientConfig.DEFAULT_API_VERSION,
                "redtrace-test/0",
                Optional::empty,
                Duration.ofSeconds(2)));
        String querySecret = "QUERY-" + UUID.randomUUID();
        GitHubApiException.Transient error = assertThrows(
                GitHubApiException.Transient.class, () -> client.get("/x?marker=" + querySecret));
        assertEquals(0, error.status());
        assertFalse(error.getMessage().contains(querySecret));
    }
}