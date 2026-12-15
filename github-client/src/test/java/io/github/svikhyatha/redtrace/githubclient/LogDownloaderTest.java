package io.github.svikhyatha.redtrace.githubclient;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LogDownloaderTest {

    private static final String SIGNATURE = "SIGNED-" + UUID.randomUUID();
    private static final String TOKEN = "test-secret-" + UUID.randomUUID();

    private record Recorded(String target, Map<String, List<String>> headers) {
        String header(String name) {
            List<String> values = headers.get(name.toLowerCase(Locale.ROOT));
            return values == null || values.isEmpty() ? null : values.get(0);
        }
    }

    @TempDir
    Path temp;

    private HttpServer server;
    private final List<Recorded> requests = new CopyOnWriteArrayList<>();
    private final List<Duration> sleeps = new ArrayList<>();

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private void record(HttpExchange exchange) {
        Map<String, List<String>> seen = new HashMap<>();
        exchange.getRequestHeaders().forEach((name, values) -> seen.put(name.toLowerCase(Locale.ROOT), List.copyOf(values)));
        requests.add(new Recorded(exchange.getRequestURI().toString(), seen));
    }

    private void stub(String path, int status, byte[] body, String... headerPairs) {
        server.createContext(path, exchange -> {
            record(exchange);
            for (int i = 0; i + 1 < headerPairs.length; i += 2) {
                exchange.getResponseHeaders().add(headerPairs[i], headerPairs[i + 1]);
            }
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            }
            exchange.close();
        });
    }

    private void stubRedirect(String apiPath, String blobPath) {
        stub(apiPath, 302, new byte[0], "Location", baseUrl() + blobPath + "?sig=" + SIGNATURE);
    }

    private void stubSequence(String path, int[] statuses, byte[] okBody) {
        AtomicInteger calls = new AtomicInteger();
        server.createContext(path, exchange -> {
            record(exchange);
            int status = statuses[Math.min(calls.getAndIncrement(), statuses.length - 1)];
            byte[] body = status == 200 ? okBody : new byte[0];
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            }
            exchange.close();
        });
    }

    private LogDownloader downloader(int maxAttempts, LogLocationPolicy policy, long maxBytes) {
        GitHubClient client = new GitHubClient(new GitHubClientConfig(
                URI.create(baseUrl()),
                GitHubClientConfig.DEFAULT_API_VERSION,
                "redtrace-test/0",
                () -> Optional.of(TOKEN),
                Duration.ofSeconds(5)));
        HttpClient blobClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        return new LogDownloader(client::get, blobClient, policy, maxBytes, maxAttempts, Duration.ofSeconds(5), sleeps::add);
    }

    private LogDownloader downloader(int maxAttempts) {
        return downloader(maxAttempts, LogLocationPolicy.allowLoopbackForTests(), 1_000_000);
    }

    private long count(String prefix) {
        return requests.stream().filter(request -> request.target().startsWith(prefix)).count();
    }

    private static byte[] gunzip(Path file) throws IOException {
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file))) {
            return in.readAllBytes();
        }
    }

    private static byte[] gzip(byte[] data) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream out = new GZIPOutputStream(bytes)) {
            out.write(data);
        }
        return bytes.toByteArray();
    }

    private static String sha256Hex(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    @Test
    void storesGzippedLogWithSizesAndChecksum() throws Exception {
        byte[] text = "line one\nline two\n".repeat(50).getBytes(UTF_8);
        stubRedirect("/logs", "/blob");
        stub("/blob", 200, text);
        Path target = temp.resolve("raw/1/2/3.log.gz");
        LogDownloadResult result = downloader(3).download("/logs", target);
        assertEquals(LogStatus.STORED, result.status());
        assertEquals(target.toAbsolutePath(), result.file().orElseThrow());
        assertArrayEquals(text, gunzip(target));
        assertEquals(text.length, result.uncompressedBytes());
        assertEquals(Files.size(target), result.compressedBytes());
        assertEquals(sha256Hex(Files.readAllBytes(target)), result.sha256().orElseThrow());
        assertFalse(Files.exists(Path.of(target + ".part")));
    }

    @Test
    void blobRequestCarriesNoCredentials() {
        stubRedirect("/logs", "/blob");
        stub("/blob", 200, "x".getBytes(UTF_8));
        downloader(3).download("/logs", temp.resolve("a.log.gz"));
        Recorded api = requests.stream().filter(r -> r.target().startsWith("/logs")).findFirst().orElseThrow();
        Recorded blob = requests.stream().filter(r -> r.target().startsWith("/blob")).findFirst().orElseThrow();
        assertEquals("Bearer " + TOKEN, api.header("authorization"));
        assertNull(blob.header("authorization"));
        assertNull(blob.header("x-github-api-version"));
        assertEquals("redtrace-harvester", blob.header("user-agent"));
    }

    @Test
    void signedUrlDoesNotAppearInTheResult() {
        stubRedirect("/logs", "/blob");
        stub("/blob", 200, "log".getBytes(UTF_8));
        LogDownloadResult result = downloader(3).download("/logs", temp.resolve("a.log.gz"));
        assertFalse(result.toString().contains(SIGNATURE));
        assertFalse(result.reason().contains(SIGNATURE));
    }

    @Test
    void apiNotFoundIsReportedWithoutTouchingStorage() {
        stub("/logs", 404, new byte[0]);
        LogDownloader downloader = downloader(3);
        LogDownloadResult result = downloader.download("/logs", temp.resolve("a.log.gz"));
        assertEquals(LogStatus.NOT_FOUND, result.status());
        assertFalse(result.hasFile());
        assertEquals(0, downloader.blobRequests());
    }

    @Test
    void apiGoneMeansExpired() {
        stub("/logs", 410, new byte[0]);
        LogDownloadResult result = downloader(3).download("/logs", temp.resolve("a.log.gz"));
        assertEquals(LogStatus.EXPIRED, result.status());
    }

    @Test
    void blobNotFoundIsUnavailableAndNotRetried() {
        stubRedirect("/logs", "/blob");
        stub("/blob", 404, new byte[0]);
        LogDownloader downloader = downloader(3);
        LogDownloadResult result = downloader.download("/logs", temp.resolve("a.log.gz"));
        assertEquals(LogStatus.UNAVAILABLE, result.status());
        assertFalse(result.reason().contains(SIGNATURE));
        assertEquals(1, downloader.blobRequests());
        assertEquals(1, count("/logs"));
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void transientBlobFailureIsRetriedWithAFreshLink() throws Exception {
        byte[] text = "recovered log".getBytes(UTF_8);
        stubRedirect("/logs", "/blob");
        stubSequence("/blob", new int[] {500, 200}, text);
        Path target = temp.resolve("a.log.gz");
        LogDownloader downloader = downloader(3);
        LogDownloadResult result = downloader.download("/logs", target);
        assertEquals(LogStatus.STORED, result.status());
        assertArrayEquals(text, gunzip(target));
        assertEquals(2, downloader.blobRequests());
        assertEquals(2, count("/logs"));
        assertEquals(List.of(Duration.ofMillis(500)), sleeps);
    }

    @Test
    void persistentBlobFailureGivesUpAfterMaxAttempts() {
        stubRedirect("/logs", "/blob");
        stubSequence("/blob", new int[] {503}, new byte[0]);
        Path target = temp.resolve("a.log.gz");
        LogDownloader downloader = downloader(3);
        LogDownloadResult result = downloader.download("/logs", target);
        assertEquals(LogStatus.FAILED, result.status());
        assertTrue(result.reason().contains("gave up after 3 attempts"));
        assertEquals(3, downloader.blobRequests());
        assertEquals(List.of(Duration.ofMillis(500), Duration.ofMillis(1000)), sleeps);
        assertFalse(Files.exists(target));
    }

    @Test
    void declaredLengthAboveTheCapIsTooLarge() {
        stubRedirect("/logs", "/blob");
        stub("/blob", 200, new byte[2000]);
        Path target = temp.resolve("a.log.gz");
        LogDownloader downloader = downloader(3, LogLocationPolicy.allowLoopbackForTests(), 1000);
        LogDownloadResult result = downloader.download("/logs", target);
        assertEquals(LogStatus.TOO_LARGE, result.status());
        assertFalse(Files.exists(target));
        assertEquals(1, downloader.blobRequests());
    }

    @Test
    void streamedBodyAboveTheCapIsTooLargeAndLeavesNoPartFile() {
        stubRedirect("/logs", "/blob");
        server.createContext("/blob", exchange -> {
            record(exchange);
            exchange.sendResponseHeaders(200, 0);
            try (OutputStream out = exchange.getResponseBody()) {
                byte[] chunk = new byte[500];
                for (int i = 0; i < 10; i++) {
                    out.write(chunk);
                }
            } catch (IOException ignored) {
                // the client stops reading once the cap is exceeded
            }
            exchange.close();
        });
        Path target = temp.resolve("a.log.gz");
        LogDownloadResult result =
                downloader(3, LogLocationPolicy.allowLoopbackForTests(), 1000).download("/logs", target);
        assertEquals(LogStatus.TOO_LARGE, result.status());
        assertFalse(Files.exists(target));
        assertFalse(Files.exists(Path.of(target + ".part")));
    }

    @Test
    void gzipEncodedBodyIsStoredAsASingleGzipLayer() throws Exception {
        byte[] text = "compressed on the wire\n".repeat(20).getBytes(UTF_8);
        stubRedirect("/logs", "/blob");
        stub("/blob", 200, gzip(text), "Content-Encoding", "gzip");
        Path target = temp.resolve("a.log.gz");
        LogDownloadResult result = downloader(3).download("/logs", target);
        assertEquals(LogStatus.STORED, result.status());
        assertArrayEquals(text, gunzip(target));
        assertEquals(text.length, result.uncompressedBytes());
    }

    @Test
    void existingFileIsNotDownloadedAgain() throws Exception {
        Path target = temp.resolve("existing.log.gz");
        Files.write(target, "old".getBytes(UTF_8));
        LogDownloader downloader = downloader(3);
        LogDownloadResult result = downloader.download("/logs", target);
        assertEquals(LogStatus.ALREADY_STORED, result.status());
        assertEquals("old", Files.readString(target));
        assertTrue(requests.isEmpty());
        assertEquals(0, downloader.blobRequests());
    }

    @Test
    void strictPolicyRejectsALoopbackLocationWithoutContactingStorage() {
        stubRedirect("/logs", "/blob");
        stub("/blob", 200, "x".getBytes(UTF_8));
        LogDownloader downloader = downloader(3, LogLocationPolicy.strict(), 1_000_000);
        LogDownloadResult result = downloader.download("/logs", temp.resolve("a.log.gz"));
        assertEquals(LogStatus.UNAVAILABLE, result.status());
        assertTrue(result.reason().contains("rejected"));
        assertFalse(result.reason().contains(SIGNATURE));
        assertEquals(0, downloader.blobRequests());
        assertEquals(0, count("/blob"));
    }

    @Test
    void nonRedirectApiResponseIsUnavailable() {
        stub("/logs", 200, "{}".getBytes(UTF_8));
        LogDownloadResult result = downloader(3).download("/logs", temp.resolve("a.log.gz"));
        assertEquals(LogStatus.UNAVAILABLE, result.status());
        assertTrue(result.reason().contains("unexpected response"));
    }

    @Test
    void rateLimitedApiErrorPropagatesInsteadOfBecomingAStatus() {
        stub("/logs", 429, new byte[0], "Retry-After", "30");
        LogDownloader downloader = downloader(3);
        assertThrows(
                GitHubApiException.RateLimited.class, () -> downloader.download("/logs", temp.resolve("a.log.gz")));
        assertEquals(0, downloader.blobRequests());
    }

    @Test
    void leftoverPartFileIsReplaced() throws Exception {
        byte[] text = "fresh".getBytes(UTF_8);
        stubRedirect("/logs", "/blob");
        stub("/blob", 200, text);
        Path target = temp.resolve("x.log.gz");
        Files.write(Path.of(target + ".part"), "junk from a crash".getBytes(UTF_8));
        LogDownloadResult result = downloader(3).download("/logs", target);
        assertEquals(LogStatus.STORED, result.status());
        assertArrayEquals(text, gunzip(target));
        assertFalse(Files.exists(Path.of(target + ".part")));
    }
}