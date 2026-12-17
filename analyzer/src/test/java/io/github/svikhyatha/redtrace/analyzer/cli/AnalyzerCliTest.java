package io.github.svikhyatha.redtrace.analyzer.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.fingerprint.Fingerprint;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AnalyzerCliTest {
    private static final String GOAL = "[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check (check-style) on project foo: You have 1 Checkstyle violation";
    private static final String LOG = "2026-01-01T00:00:00.0000000Z ##[group]Run mvn verify\n"
            + "2026-01-01T00:00:01.0000000Z [INFO] Building foo\n"
            + "2026-01-01T00:00:02.0000000Z " + GOAL + "\n"
            + "2026-01-01T00:00:03.0000000Z ##[error]Process completed with exit code 1.\n";

    private record Out(int code, String out, String err) {}

    private static Out run(long max, String... args) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        ByteArrayOutputStream e = new ByteArrayOutputStream();
        int code = AnalyzerCli.run(args, max, new PrintStream(o, true, StandardCharsets.UTF_8),
                new PrintStream(e, true, StandardCharsets.UTF_8));
        return new Out(code, o.toString(StandardCharsets.UTF_8), e.toString(StandardCharsets.UTF_8));
    }

    private static Path write(Path dir, byte[] data) throws IOException {
        Path p = dir.resolve("job.log");
        Files.write(p, data);
        return p;
    }

    @Test
    void printsTheExpectedJson(@TempDir Path tmp) throws IOException {
        Path p = write(tmp, LOG.getBytes(StandardCharsets.UTF_8));
        String fp = Fingerprint.of(List.of(GOAL)).orElseThrow();
        Out r = run(AnalyzerCli.MAX_BYTES, p.toString());
        assertEquals(0, r.code());
        assertEquals("{\n"
                + "  \"failureClass\": \"STATIC_ANALYSIS\",\n"
                + "  \"alsoMatched\": [],\n"
                + "  \"failingStep\": \"Run mvn verify\",\n"
                + "  \"evidence\": [\n"
                + "    \"" + GOAL + "\"\n"
                + "  ],\n"
                + "  \"fingerprint\": \"" + fp + "\"\n"
                + "}\n", r.out());
        assertEquals("", r.err());
    }

    @Test
    void unknownLogPrintsNullsAndTailEvidence(@TempDir Path tmp) throws IOException {
        Path p = write(tmp, "just one line\n".getBytes(StandardCharsets.UTF_8));
        Out r = run(AnalyzerCli.MAX_BYTES, p.toString());
        assertEquals(0, r.code());
        assertTrue(r.out().contains("\"failureClass\": \"UNKNOWN\""));
        assertTrue(r.out().contains("\"failingStep\": null"));
        assertTrue(r.out().contains("\"just one line\""));
    }

    @Test
    void emptyFileGivesNullFingerprintAndEmptyEvidence(@TempDir Path tmp) throws IOException {
        Out r = run(AnalyzerCli.MAX_BYTES, write(tmp, new byte[0]).toString());
        assertEquals(0, r.code());
        assertTrue(r.out().contains("\"evidence\": []"));
        assertTrue(r.out().contains("\"fingerprint\": null"));
    }

    @Test
    void bomIsIgnored(@TempDir Path tmp) throws IOException {
        byte[] body = LOG.getBytes(StandardCharsets.UTF_8);
        byte[] withBom = new byte[body.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(body, 0, withBom, 3, body.length);
        Out r = run(AnalyzerCli.MAX_BYTES, write(tmp, withBom).toString());
        assertTrue(r.out().contains("\"failingStep\": \"Run mvn verify\""));
    }

    @Test
    void wrongNumberOfArgumentsIsUsageError() {
        Out r = run(AnalyzerCli.MAX_BYTES);
        assertEquals(2, r.code());
        assertTrue(r.err().startsWith("usage:"));
        assertEquals("", r.out());
    }

    @Test
    void missingFileIsOneLineError(@TempDir Path tmp) {
        Out r = run(AnalyzerCli.MAX_BYTES, tmp.resolve("nope.log").toString());
        assertEquals(1, r.code());
        assertTrue(r.err().startsWith("error: not a readable file"));
        assertEquals("", r.out());
    }

    @Test
    void directoryIsNotAReadableFile(@TempDir Path tmp) {
        assertEquals(1, run(AnalyzerCli.MAX_BYTES, tmp.toString()).code());
    }

    @Test
    void invalidUtf8IsRejected(@TempDir Path tmp) throws IOException {
        Out r = run(AnalyzerCli.MAX_BYTES, write(tmp, new byte[] {'a', (byte) 0xFF, '\n'}).toString());
        assertEquals(1, r.code());
        assertTrue(r.err().contains("not valid UTF-8"));
    }

    @Test
    void tooLargeFileIsRejected(@TempDir Path tmp) throws IOException {
        Out r = run(10, write(tmp, "0123456789ABC".getBytes(StandardCharsets.UTF_8)).toString());
        assertEquals(1, r.code());
        assertTrue(r.err().contains("larger than 10 bytes"));
    }
}
