package io.github.svikhyatha.redtrace.githubclient;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Downloads one job log: asks the GitHub API for the temporary redirect, fetches the redirect target with
 * a separate client that carries no credentials, and stores the log gzipped with an atomic move.
 * The redirect URL is never logged, stored or put into a result.
 * Only NotFound is mapped to a status; rate limits, budget errors and other API errors propagate.
 */
public final class LogDownloader {

    public static final long DEFAULT_MAX_BYTES = 64L * 1024 * 1024;
    private static final String USER_AGENT = "redtrace-harvester";

    private final GitHubRequester api;
    private final HttpClient blobClient;
    private final LogLocationPolicy policy;
    private final long maxBytes;
    private final int maxAttempts;
    private final Duration blobTimeout;
    private final Sleeper sleeper;
    private final AtomicInteger blobRequests = new AtomicInteger();

    public LogDownloader(
            GitHubRequester api, LogLocationPolicy policy, long maxBytes, int maxAttempts, Duration blobTimeout) {
        this(api, defaultBlobClient(blobTimeout), policy, maxBytes, maxAttempts, blobTimeout, Sleeper.SYSTEM);
    }

    LogDownloader(
            GitHubRequester api,
            HttpClient blobClient,
            LogLocationPolicy policy,
            long maxBytes,
            int maxAttempts,
            Duration blobTimeout,
            Sleeper sleeper) {
        this.api = Objects.requireNonNull(api, "api");
        this.blobClient = Objects.requireNonNull(blobClient, "blobClient");
        this.policy = Objects.requireNonNull(policy, "policy");
        this.blobTimeout = Objects.requireNonNull(blobTimeout, "blobTimeout");
        this.sleeper = Objects.requireNonNull(sleeper, "sleeper");
        if (blobClient.followRedirects() != HttpClient.Redirect.NEVER) {
            throw new IllegalArgumentException("blob HttpClient must not follow redirects");
        }
        if (maxBytes < 1) {
            throw new IllegalArgumentException("maxBytes must be at least 1");
        }
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be at least 1");
        }
        this.maxBytes = maxBytes;
        this.maxAttempts = maxAttempts;
    }

    private static HttpClient defaultBlobClient(Duration timeout) {
        Objects.requireNonNull(timeout, "blobTimeout");
        return HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(timeout)
                .build();
    }

    /** Number of requests sent to log storage (not counted against the GitHub API budget). */
    public int blobRequests() {
        return blobRequests.get();
    }

    public LogDownloadResult download(String logsPath, Path target) {
        Objects.requireNonNull(logsPath, "logsPath");
        Objects.requireNonNull(target, "target");
        Path absolute = target.toAbsolutePath();
        Path part = absolute.resolveSibling(absolute.getFileName() + ".part");
        try {
            if (Files.exists(absolute)) {
                return LogDownloadResult.alreadyStored(absolute, Files.size(absolute));
            }
            Files.createDirectories(absolute.getParent());
            Files.deleteIfExists(part);
        } catch (IOException e) {
            return LogDownloadResult.without(
                    LogStatus.FAILED, "cannot prepare the target folder (" + e.getClass().getSimpleName() + ")");
        }

        String lastReason = "no attempt made";
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            if (attempt > 1 && !pauseBeforeRetry(attempt)) {
                return LogDownloadResult.without(LogStatus.FAILED, "interrupted while waiting to retry");
            }
            GitHubResponse response;
            try {
                response = api.get(logsPath);
            } catch (GitHubApiException.NotFound e) {
                return e.status() == 410
                        ? LogDownloadResult.without(LogStatus.EXPIRED, "HTTP 410 from the log endpoint")
                        : LogDownloadResult.without(LogStatus.NOT_FOUND, "HTTP " + e.status() + " from the log endpoint");
            }
            Optional<URI> location = response.location();
            if (response.status() / 100 != 3 || location.isEmpty()) {
                return LogDownloadResult.without(
                        LogStatus.UNAVAILABLE,
                        "unexpected response from the log endpoint (HTTP " + response.status() + ")");
            }
            Optional<String> violation = policy.violation(location.get());
            if (violation.isPresent()) {
                return LogDownloadResult.without(LogStatus.UNAVAILABLE, "log location rejected: " + violation.get());
            }
            Attempt result = fetch(location.get(), part, absolute);
            if (result.result() != null) {
                return result.result();
            }
            lastReason = result.reason();
        }
        return LogDownloadResult.without(
                LogStatus.FAILED, "gave up after " + maxAttempts + " attempts: " + lastReason);
    }

    private record Attempt(LogDownloadResult result, String reason) {
    }

    private static Attempt done(LogDownloadResult result) {
        return new Attempt(result, result.reason());
    }

    private static Attempt retry(String reason) {
        return new Attempt(null, reason);
    }

    private Attempt fetch(URI location, Path part, Path target) {
        HttpRequest request = HttpRequest.newBuilder(location)
                .GET()
                .timeout(blobTimeout)
                .header("User-Agent", USER_AGENT)
                .build();
        blobRequests.incrementAndGet();
        HttpResponse<InputStream> response;
        try {
            response = blobClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException e) {
            return retry("I/O failure (" + e.getClass().getSimpleName() + ") contacting log storage");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return done(LogDownloadResult.without(LogStatus.FAILED, "interrupted while downloading the log"));
        }
        try (InputStream body = response.body()) {
            int status = response.statusCode();
            if (status == 404 || status == 410) {
                return done(LogDownloadResult.without(LogStatus.UNAVAILABLE, "log storage returned HTTP " + status));
            }
            if (status == 403 || status >= 500) {
                return retry("log storage returned HTTP " + status);
            }
            if (status != 200) {
                return done(LogDownloadResult.without(LogStatus.UNAVAILABLE, "log storage returned HTTP " + status));
            }
            boolean gzipped = response.headers()
                    .firstValue("content-encoding")
                    .map(value -> value.trim().equalsIgnoreCase("gzip"))
                    .orElse(false);
            if (!gzipped && declaredLength(response.headers()) > maxBytes) {
                return done(LogDownloadResult.without(
                        LogStatus.TOO_LARGE, "declared length is larger than the " + maxBytes + " byte cap"));
            }
            return done(writeAtomically(body, gzipped, part, target));
        } catch (IOException e) {
            deleteQuietly(part);
            return retry("I/O failure (" + e.getClass().getSimpleName() + ") while reading the log");
        }
    }

    private LogDownloadResult writeAtomically(InputStream rawBody, boolean gzipped, Path part, Path target)
            throws IOException {
        MessageDigest digest = sha256();
        long uncompressed = 0;
        boolean tooLarge = false;
        Files.deleteIfExists(part);
        try (InputStream body = gzipped ? new GZIPInputStream(rawBody) : rawBody;
                FileChannel channel = FileChannel.open(part, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
                OutputStream fileOut = Channels.newOutputStream(channel);
                DigestOutputStream digestOut = new DigestOutputStream(fileOut, digest);
                GZIPOutputStream gzip = new GZIPOutputStream(digestOut)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = body.read(buffer)) != -1) {
                uncompressed += read;
                if (uncompressed > maxBytes) {
                    tooLarge = true;
                    break;
                }
                gzip.write(buffer, 0, read);
            }
            if (!tooLarge) {
                gzip.finish();
                gzip.flush();
                channel.force(true);
            }
        }
        if (tooLarge) {
            Files.deleteIfExists(part);
            return LogDownloadResult.without(LogStatus.TOO_LARGE, "log is larger than the " + maxBytes + " byte cap");
        }
        long compressed = Files.size(part);
        Files.move(part, target, StandardCopyOption.ATOMIC_MOVE);
        return LogDownloadResult.stored(target, uncompressed, compressed, HexFormat.of().formatHex(digest.digest()));
    }

    private boolean pauseBeforeRetry(int attempt) {
        try {
            sleeper.sleep(Duration.ofMillis(500L << Math.min(attempt - 2, 10)));
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static long declaredLength(HttpHeaders headers) {
        return headers.firstValue("content-length")
                .map(value -> {
                    try {
                        return Long.parseLong(value.trim());
                    } catch (NumberFormatException e) {
                        return -1L;
                    }
                })
                .orElse(-1L);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // best effort: the next attempt deletes it again before writing
        }
    }
}