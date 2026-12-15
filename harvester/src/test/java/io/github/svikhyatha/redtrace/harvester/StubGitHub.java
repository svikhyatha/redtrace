package io.github.svikhyatha.redtrace.harvester;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A local stand-in for the GitHub API and for log storage. Records every request. */
final class StubGitHub implements AutoCloseable {

    static final String SIGNATURE = "SIGNED-" + UUID.randomUUID();
    private static final Pattern LOGS = Pattern.compile("/repos/[^/]+/[^/]+/actions/jobs/(\\d+)/logs");

    private record Seen(String path, String authorization) {
    }

    private final HttpServer server;
    private final Map<String, String> bodies = new ConcurrentHashMap<>();
    private final Map<Long, byte[]> logs = new ConcurrentHashMap<>();
    private final Map<Long, Integer> logApiStatus = new ConcurrentHashMap<>();
    private final List<Seen> seen = new CopyOnWriteArrayList<>();

    StubGitHub() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot start the stub server", e);
        }
        server.createContext("/", this::handle);
        server.start();
    }

    URI baseUrl() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    static String run(long id, int attempt) {
        return "{\"id\":" + id + ",\"run_attempt\":" + attempt
                + ",\"conclusion\":\"failure\",\"head_sha\":\"abc123\",\"event\":\"push\"}";
    }

    static String job(long id, String conclusion) {
        return "{\"id\":" + id + ",\"name\":\"build-" + id + "\",\"conclusion\":\"" + conclusion + "\"}";
    }

    StubGitHub repo(String owner, String name, long id) {
        bodies.put("/repos/" + owner + "/" + name,
                "{\"id\":" + id + ",\"full_name\":\"" + owner + "/" + name + "\",\"private\":false,\"fork\":false,"
                        + "\"archived\":false,\"license\":{\"spdx_id\":\"Apache-2.0\"},\"language\":\"Java\","
                        + "\"default_branch\":\"main\"}");
        return this;
    }

    StubGitHub runs(String owner, String name, String... runObjects) {
        return runsBody(owner, name,
                "{\"total_count\":" + runObjects.length + ",\"workflow_runs\":[" + String.join(",", runObjects) + "]}");
    }

    StubGitHub runsBody(String owner, String name, String body) {
        bodies.put("/repos/" + owner + "/" + name + "/actions/runs", body);
        return this;
    }

    StubGitHub jobs(String owner, String name, long runId, int attempt, int totalCount, String... jobObjects) {
        bodies.put("/repos/" + owner + "/" + name + "/actions/runs/" + runId + "/attempts/" + attempt + "/jobs",
                "{\"total_count\":" + totalCount + ",\"jobs\":[" + String.join(",", jobObjects) + "]}");
        return this;
    }

    StubGitHub log(long jobId, String text) {
        logs.put(jobId, text.getBytes(StandardCharsets.UTF_8));
        return this;
    }

    StubGitHub logApiStatus(long jobId, int status) {
        logApiStatus.put(jobId, status);
        return this;
    }

    List<String> requests() {
        return seen.stream().map(Seen::path).toList();
    }

    long apiCount() {
        return seen.stream().filter(entry -> !entry.path().startsWith("/blob/")).count();
    }

    long blobCount() {
        return seen.stream().filter(entry -> entry.path().startsWith("/blob/")).count();
    }

    List<String> authorizationsOfApiRequests() {
        return seen.stream().filter(entry -> !entry.path().startsWith("/blob/")).map(Seen::authorization).toList();
    }

    List<String> authorizationsOfBlobRequests() {
        return seen.stream().filter(entry -> entry.path().startsWith("/blob/")).map(Seen::authorization).toList();
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        URI uri = exchange.getRequestURI();
        String path = uri.getPath();
        seen.add(new Seen(
                uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery(),
                exchange.getRequestHeaders().getFirst("Authorization")));

        if (path.startsWith("/blob/")) {
            byte[] content = logs.get(Long.parseLong(path.substring("/blob/".length())));
            if (content == null) {
                reply(exchange, 404, "{}");
            } else {
                exchange.sendResponseHeaders(200, content.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(content);
                }
                exchange.close();
            }
            return;
        }
        Matcher logsMatch = LOGS.matcher(path);
        if (logsMatch.matches()) {
            long jobId = Long.parseLong(logsMatch.group(1));
            Integer forced = logApiStatus.get(jobId);
            if (forced != null) {
                reply(exchange, forced, forced == 403 ? "{\"message\":\"Must have admin rights to Repository.\"}" : "{}");
            } else if (logs.containsKey(jobId)) {
                exchange.getResponseHeaders().add("Location", baseUrl() + "/blob/" + jobId + "?sig=" + SIGNATURE);
                exchange.sendResponseHeaders(302, -1);
                exchange.close();
            } else {
                reply(exchange, 404, "{}");
            }
            return;
        }
        String body = bodies.get(path);
        if (body == null) {
            reply(exchange, 404, "{}");
        } else {
            reply(exchange, 200, body);
        }
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.getResponseHeaders().add("X-RateLimit-Limit", "60");
        exchange.getResponseHeaders().add("X-RateLimit-Remaining", "50");
        exchange.getResponseHeaders().add("X-RateLimit-Reset", String.valueOf(Instant.now().plusSeconds(3600).getEpochSecond()));
        exchange.getResponseHeaders().add("X-RateLimit-Resource", "core");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
        exchange.close();
    }
}