package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.security.Signature;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Runs the real client against a small fake GitHub on localhost. */
class GitHubAppClientTest {
    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");
    private final JsonMapper json = new JsonMapper();
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private final Map<String, String> seen = new ConcurrentHashMap<>();
    private HttpServer server;
    private String base;
    private MovableClock clock;
    private GitHubAppClient client;
    private int tokenStatus = 201;
    private String logLocation;

    static final class MovableClock extends Clock {
        Instant now = NOW;

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @BeforeAll
    static void keys() throws Exception {
        AppJwtTest.makeKey();
    }

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        base = "http://127.0.0.1:" + server.getAddress().getPort();
        logLocation = base + "/signed-download/9001";
        server.createContext("/", this::handle);
        server.start();
        clock = new MovableClock();
        String pem = AppJwtTest.pem("RSA PRIVATE KEY", AppJwtTest.pkcs1());
        client = new GitHubAppClient(new GitHubAppProperties("123", pem, "s", base),
                HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build(), json, clock);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private void handle(HttpExchange x) throws IOException {
        String call = x.getRequestMethod() + " " + x.getRequestURI().getPath();
        calls.add(call);
        String auth = x.getRequestHeaders().getFirst("Authorization");
        seen.put(call + " auth", auth == null ? "none" : auth);
        seen.put(call + " body", new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        switch (call) {
            case "POST /app/installations/77/access_tokens" -> reply(x, tokenStatus,
                    "{\"token\":\"ghs_fake" + calls.size() + "\",\"expires_at\":\"" + NOW.plus(Duration.ofHours(1)) + "\"}");
            case "GET /repos/octo-org/example/actions/jobs/9001/logs" -> {
                x.getResponseHeaders().add("Location", logLocation);
                x.sendResponseHeaders(302, -1);
                x.close();
            }
            case "GET /signed-download/9001" -> reply(x, 200, TestFiles.LOG);
            case "POST /repos/octo-org/example/check-runs" -> reply(x, 201, "{\"id\":1}");
            default -> reply(x, 404, "{}");
        }
    }

    private static void reply(HttpExchange x, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        x.sendResponseHeaders(status, b.length);
        x.getResponseBody().write(b);
        x.close();
    }

    @Test
    void theTokenIsAskedForWithASignedJwtAndCached() throws Exception {
        String token = client.installationToken(77);
        assertEquals("ghs_fake1", token);
        String auth = seen.get("POST /app/installations/77/access_tokens auth");
        assertTrue(auth.startsWith("Bearer "));
        String[] jwt = auth.substring(7).split("\\.");
        Signature rsa = Signature.getInstance("SHA256withRSA");
        rsa.initVerify(AppJwtTest.keys.getPublic());
        rsa.update((jwt[0] + "." + jwt[1]).getBytes(StandardCharsets.US_ASCII));
        assertTrue(rsa.verify(Base64.getUrlDecoder().decode(jwt[2])));

        clock.now = NOW.plus(Duration.ofMinutes(54));
        assertEquals("ghs_fake1", client.installationToken(77));
        assertEquals(1, calls.size());

        clock.now = NOW.plus(Duration.ofMinutes(56));
        assertEquals("ghs_fake2", client.installationToken(77));
        assertEquals(2, calls.size());
    }

    @Test
    void aRefusedTokenRequestFailsWithTheStatusOnly() {
        tokenStatus = 401;
        GitHubException e = assertThrows(GitHubException.class, () -> client.installationToken(77));
        assertEquals("installation token: GitHub answered 401", e.getMessage());
    }

    @Test
    void theLogFollowsTheRedirectWithoutSendingTheToken() {
        assertEquals(TestFiles.LOG, client.jobLog("octo-org/example", 9001, "ghs_secret"));
        assertEquals("Bearer ghs_secret", seen.get("GET /repos/octo-org/example/actions/jobs/9001/logs auth"));
        assertEquals("none", seen.get("GET /signed-download/9001 auth"));
    }

    @Test
    void aRedirectToAPlainHttpAddressElsewhereIsRefused() {
        logLocation = "http://evil.example/steal";
        assertThrows(GitHubException.class, () -> client.jobLog("octo-org/example", 9001, "ghs_secret"));
        assertEquals(1, calls.size());
    }

    @Test
    void aMissingJobFails() {
        GitHubException e = assertThrows(GitHubException.class, () -> client.jobLog("octo-org/example", 1, "t"));
        assertFalse(e.getMessage().contains("t\""));
        assertEquals("job log: GitHub answered 404", e.getMessage());
    }

    @Test
    void theCheckRunIsNeutralAndCarriesTheText() {
        client.createCheckRun("octo-org/example", "0123456789abcdef0123456789abcdef01234567", "INFRA_NETWORK",
                "summary with \"quotes\"\nand lines", "ghs_secret");
        assertEquals("Bearer ghs_secret", seen.get("POST /repos/octo-org/example/check-runs auth"));
        JsonNode body = json.readTree(seen.get("POST /repos/octo-org/example/check-runs body"));
        assertEquals("Redtrace", body.path("name").asString());
        assertEquals("0123456789abcdef0123456789abcdef01234567", body.path("head_sha").asString());
        assertEquals("completed", body.path("status").asString());
        assertEquals("neutral", body.path("conclusion").asString());
        assertEquals("INFRA_NETWORK", body.path("output").path("title").asString());
        assertEquals("summary with \"quotes\"\nand lines", body.path("output").path("summary").asString());
    }

    @Test
    void propertiesNeverPrintTheSecrets() {
        GitHubAppProperties p = new GitHubAppProperties("123", "KEYTEXT", "SECRETTEXT", null);
        assertFalse(p.toString().contains("KEYTEXT"));
        assertFalse(p.toString().contains("SECRETTEXT"));
        assertEquals("https://api.github.com", p.apiUrl());
        assertTrue(p.configured());
        assertFalse(new GitHubAppProperties("123", "", "s", null).configured());
        assertNull(new GitHubAppProperties(null, null, null, null).appId());
    }
}
