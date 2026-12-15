package io.github.svikhyatha.redtrace.githubclient;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/** Result of {@link LogDownloader#download}. The reason is short and never contains a URL. */
public record LogDownloadResult(
        LogStatus status,
        Optional<Path> file,
        long uncompressedBytes,
        long compressedBytes,
        Optional<String> sha256,
        String reason) {

    public LogDownloadResult {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(sha256, "sha256");
        Objects.requireNonNull(reason, "reason");
    }

    static LogDownloadResult stored(Path file, long uncompressedBytes, long compressedBytes, String sha256) {
        return new LogDownloadResult(
                LogStatus.STORED, Optional.of(file), uncompressedBytes, compressedBytes, Optional.of(sha256), "stored");
    }

    static LogDownloadResult alreadyStored(Path file, long compressedBytes) {
        return new LogDownloadResult(
                LogStatus.ALREADY_STORED, Optional.of(file), 0, compressedBytes, Optional.empty(), "target file already exists");
    }

    static LogDownloadResult without(LogStatus status, String reason) {
        return new LogDownloadResult(status, Optional.empty(), 0, 0, Optional.empty(), reason);
    }

    public boolean hasFile() {
        return file.isPresent();
    }
}