package io.github.svikhyatha.redtrace.github;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Calls the GitHub REST API as the GitHub App. Installation tokens are cached in memory until 5 minutes before
 * they expire. The private key is read on first use, so the app starts without it.
 */
class GitHubAppClient implements GitHubApi {
    /** Largest job log downloaded, in bytes. Bigger logs are refused rather than held in memory. */
    static final int MAX_LOG_BYTES = 64 * 1024 * 1024;
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final Duration REFRESH_BEFORE = Duration.ofMinutes(5);

    private final GitHubAppProperties props;
    private final HttpClient http;
    private final JsonMapper json;
    private final Clock clock;
    private final Map<Long, Token> tokens = new ConcurrentHashMap<>();
    private volatile PrivateKey key;

    private record Token(String value, Instant expiresAt) {
    }

    GitHubAppClient(GitHubAppProperties props, HttpClient http, JsonMapper json, Clock clock) {
        this.props = props;
        this.http = http;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public String installationToken(long installationId) {
        Token cached = tokens.get(installationId);
        if (cached != null && clock.instant().isBefore(cached.expiresAt().minus(REFRESH_BEFORE))) {
            return cached.value();
        }
        String jwt = AppJwt.create(props.appId(), key(), clock.instant());
        HttpResponse<String> res = send(api("/app/installations/" + installationId + "/access_tokens")
                .header("Authorization", "Bearer " + jwt)
                .POST(HttpRequest.BodyPublishers.noBody()).build(), "installation token");
        expect(res.statusCode(), 201, "installation token");
        JsonNode body = json.readTree(res.body());
        Token token = new Token(body.path("token").asString(), Instant.parse(body.path("expires_at").asString()));
        if (token.value().isEmpty()) {
            throw new GitHubException("installation token: no token in the answer");
        }
        tokens.put(installationId, token);
        return token.value();
    }

    @Override
    public String jobLog(String repo, long jobId, String token) {
        HttpResponse<InputStream> first = sendStream(api("/repos/" + repo + "/actions/jobs/" + jobId + "/logs")
                .header("Authorization", "Bearer " + token).GET().build());
        if (first.statusCode() == 302) {
            close(first);
            String location = first.headers().firstValue("Location")
                    .orElseThrow(() -> new GitHubException("job log: redirect without a location"));
            URI target = URI.create(location);
            if (!"https".equals(target.getScheme()) && !sameHost(target)) {
                throw new GitHubException("job log: redirect to an unexpected address");
            }
            // The redirect target is a signed download link: the token is not sent there.
            first = sendStream(HttpRequest.newBuilder(target).timeout(TIMEOUT).GET().build());
        }
        if (first.statusCode() != 200) {
            close(first);
            throw new GitHubException("job log: GitHub answered " + first.statusCode());
        }
        try (InputStream in = first.body()) {
            byte[] bytes = in.readNBytes(MAX_LOG_BYTES + 1);
            if (bytes.length > MAX_LOG_BYTES) {
                throw new GitHubException("job log: larger than " + MAX_LOG_BYTES + " bytes");
            }
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new GitHubException("job log: download failed", e);
        }
    }

    @Override
    public void createCheckRun(String repo, String headSha, String name, String title, String summary, String token) {
        String body = json.writeValueAsString(Map.of(
                "name", name,
                "head_sha", headSha,
                "status", "completed",
                "conclusion", "neutral",
                "output", Map.of("title", title, "summary", summary)));
        HttpResponse<String> res = send(api("/repos/" + repo + "/check-runs")
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), "check run");
        expect(res.statusCode(), 201, "check run");
    }

    private PrivateKey key() {
        PrivateKey k = key;
        if (k == null) {
            k = AppJwt.parsePrivateKey(props.privateKey());
            key = k;
        }
        return k;
    }

    private HttpRequest.Builder api(String path) {
        return HttpRequest.newBuilder(URI.create(props.apiUrl() + path))
                .timeout(TIMEOUT)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "redtrace");
    }

    private boolean sameHost(URI target) {
        URI api = URI.create(props.apiUrl());
        return api.getScheme().equals(target.getScheme()) && api.getHost().equals(target.getHost());
    }

    private HttpResponse<String> send(HttpRequest req, String what) {
        try {
            return http.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new GitHubException(what + ": request failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GitHubException(what + ": interrupted", e);
        }
    }

    private HttpResponse<InputStream> sendStream(HttpRequest req) {
        try {
            return http.send(req, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException e) {
            throw new GitHubException("job log: request failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GitHubException("job log: interrupted", e);
        }
    }

    private static void close(HttpResponse<InputStream> res) {
        try {
            res.body().close();
        } catch (IOException ignored) {
            // nothing to do
        }
    }

    private static void expect(int status, int wanted, String what) {
        if (status != wanted) {
            throw new GitHubException(what + ": GitHub answered " + status);
        }
    }
}
