package io.github.svikhyatha.redtrace.github;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

final class TestFiles {
    static final String SECRET = "test-secret-not-real";
    /** A failed Maven step as GitHub serves it: every line starts with a timestamp. */
    static final String LOG = """
            2026-12-22T10:00:00.0000000Z ##[group]Run mvn -B verify
            2026-12-22T10:00:01.0000000Z curl: (6) Could not resolve host: repo.example.invalid
            2026-12-22T10:00:01.1000000Z ##[error]Process completed with exit code 6.
            """;

    private TestFiles() {
    }

    static String failedJobEvent() {
        try (InputStream in = TestFiles.class.getResourceAsStream("/github/workflow-job-failed.json")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String sign(String secret, String body) {
        return "sha256=" + HexFormat.of().formatHex(
                WebhookSignature.hmac(secret, body.getBytes(StandardCharsets.UTF_8)));
    }
}
