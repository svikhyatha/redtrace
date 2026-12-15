package io.github.svikhyatha.redtrace.githubclient;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GitHubClientErrorDetailTest {

    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private void stub(String path, int status, String body) {
        server.createContext(path, exchange -> {
            byte[] bytes = body.getBytes(UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
            exchange.close();
        });
    }

    private GitHubClient client() {
        return new GitHubClient(new GitHubClientConfig(
                URI.create("http://127.0.0.1:" + server.getAddress().getPort()),
                GitHubClientConfig.DEFAULT_API_VERSION,
                "redtrace-test/0",
                Optional::empty,
                Duration.ofSeconds(5)));
    }

    @Test
    void clientErrorCarriesGitHubsMessageButNotTheRestOfTheBody() {
        stub("/private", 403,
                "{\"message\":\"Must have admin rights to Repository.\",\"documentation_url\":\"https://docs.github.com/rest/x\"}");
        GitHubApiException.Client error = assertThrows(GitHubApiException.Client.class, () -> client().get("/private"));
        assertEquals(403, error.status());
        assertTrue(error.getMessage().endsWith(": Must have admin rights to Repository."), error.getMessage());
        assertFalse(error.getMessage().contains("documentation_url"));
        assertFalse(error.getMessage().contains("docs.github.com"));
    }

    @Test
    void theQueryStringNeverAppearsInTheMessage() {
        String querySecret = "QUERY-" + UUID.randomUUID();
        stub("/q", 403, "{\"message\":\"Forbidden\"}");
        GitHubApiException.Client error =
                assertThrows(GitHubApiException.Client.class, () -> client().get("/q?marker=" + querySecret));
        assertTrue(error.getMessage().endsWith(": Forbidden"));
        assertFalse(error.getMessage().contains(querySecret));
    }

    @Test
    void aVeryLongMessageIsTruncated() {
        stub("/long", 403, "{\"message\":\"" + "a".repeat(500) + "\"}");
        GitHubApiException.Client error = assertThrows(GitHubApiException.Client.class, () -> client().get("/long"));
        assertTrue(error.getMessage().endsWith("..."));
        assertTrue(error.getMessage().length() < 300, "length " + error.getMessage().length());
    }

    @Test
    void escapedNewlinesAndQuotesAreCleanedUp() {
        stub("/esc", 403, "{\"message\":\"first line\\nsecond \\\"quoted\\\" part\"}");
        GitHubApiException.Client error = assertThrows(GitHubApiException.Client.class, () -> client().get("/esc"));
        assertTrue(error.getMessage().endsWith(": first line second \"quoted\" part"), error.getMessage());
    }

    @Test
    void aBodyWithoutAMessageAddsNothing() {
        stub("/bad", 422, "<html>nope</html>");
        GitHubApiException.Client error = assertThrows(GitHubApiException.Client.class, () -> client().get("/bad"));
        assertTrue(error.getMessage().startsWith("HTTP 422 from "));
        assertFalse(error.getMessage().contains("nope"));
        assertFalse(error.getMessage().contains(": "));
    }
}