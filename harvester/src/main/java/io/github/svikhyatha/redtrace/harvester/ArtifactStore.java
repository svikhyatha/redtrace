package io.github.svikhyatha.redtrace.harvester;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Folder layout under the data folder and atomic, never-overwriting writes. State is the files
 * themselves: a file exists only if it was written completely.
 *
 * <pre>
 * raw/{repoId}/repo.json
 * raw/{repoId}/runs/{runId}-{attempt}.json
 * raw/{repoId}/jobs/{runId}-{attempt}.json
 * raw/{repoId}/logs/{jobId}.log.gz and {jobId}.meta.json (the meta file is written last)
 * logs/harvest-{yyyyMMdd-HHmmss}.txt
 * </pre>
 */
final class ArtifactStore {

    private static final Pattern STAMP = Pattern.compile("[0-9]{8}-[0-9]{6}");

    private final Path root;

    ArtifactStore(Path root) {
        this.root = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
    }

    Path root() {
        return root;
    }

    Path repoFile(long repoId) {
        return repoDir(repoId).resolve("repo.json");
    }

    Path runFile(long repoId, long runId, int attempt) {
        return repoDir(repoId).resolve("runs").resolve(positive(runId, "runId") + "-" + attempt(attempt) + ".json");
    }

    Path jobsFile(long repoId, long runId, int attempt) {
        return repoDir(repoId).resolve("jobs").resolve(positive(runId, "runId") + "-" + attempt(attempt) + ".json");
    }

    Path logFile(long repoId, long jobId) {
        return repoDir(repoId).resolve("logs").resolve(positive(jobId, "jobId") + ".log.gz");
    }

    Path logMetaFile(long repoId, long jobId) {
        return repoDir(repoId).resolve("logs").resolve(positive(jobId, "jobId") + ".meta.json");
    }

    Path reportFile(String stamp) {
        if (stamp == null || !STAMP.matcher(stamp).matches()) {
            throw new IllegalArgumentException("stamp must look like yyyyMMdd-HHmmss");
        }
        return root.resolve("logs").resolve("harvest-" + stamp + ".txt");
    }

    /** Path relative to the data folder with forward slashes. */
    String relative(Path path) {
        return root.relativize(path.toAbsolutePath().normalize()).toString().replace('\\', '/');
    }

    boolean exists(Path path) {
        return Files.exists(path);
    }

    String read(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path.getFileName(), e);
        }
    }

    /**
     * Writes the file through a .part file that is flushed and then moved atomically. Returns false and
     * changes nothing if the target already exists. A stale .part file from a crash is replaced.
     */
    boolean writeIfAbsent(Path target, String content) {
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        try {
            if (Files.exists(target)) {
                return false;
            }
            Files.createDirectories(target.getParent());
            Path part = target.resolveSibling(target.getFileName() + ".part");
            Files.deleteIfExists(part);
            try (FileChannel channel =
                    FileChannel.open(part, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            Files.move(part, target, StandardCopyOption.ATOMIC_MOVE);
            return true;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write " + target.getFileName(), e);
        }
    }

    private Path repoDir(long repoId) {
        return root.resolve("raw").resolve(Long.toString(positive(repoId, "repoId")));
    }

    private static long positive(long value, String name) {
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be positive");
        }
        return value;
    }

    private static int attempt(int value) {
        if (value < 1) {
            throw new IllegalArgumentException("attempt must be at least 1");
        }
        return value;
    }
}