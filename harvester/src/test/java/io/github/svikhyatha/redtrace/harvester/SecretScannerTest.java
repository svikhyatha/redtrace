package io.github.svikhyatha.redtrace.harvester;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Every fake secret is assembled at runtime from pieces, so no token-shaped literal exists in this source
 * file (a public repository's push protection could otherwise reject the commit).
 */
class SecretScannerTest {

    private final SecretScanner scanner = new SecretScanner();

    @TempDir
    Path temp;

    private static String githubToken() {
        return "ghp" + "_" + "aB3".repeat(12);
    }

    private static String fineGrainedToken() {
        return "github" + "_pat_" + "x1Y2z3".repeat(5);
    }

    private static String awsKey() {
        return "AKIA" + "ABCDEFGHIJKLMNOP";
    }

    private static String privateKeyHeader() {
        return "-----BEGIN " + "RSA PRIVATE KEY-----";
    }

    private static String jwt() {
        return "eyJ" + "hbGciOiJIUzI1NiJ9" + "." + "eyJ" + "zdWIiOiIxMjM0NTY3ODkwIn0" + "." + "dGVzdHNpZ25hdHVyZQ";
    }

    private static String urlWithCredentials() {
        return "https://builduser:" + "s3cr3tPassw0rd" + "@example.com/repo.git";
    }

    private static String genericValue() {
        return "Zk3pQ9vXr2LmT8wYb4NcHd7s";
    }

    private static Set<SecretScanner.Kind> kinds(SecretScanner.ScanResult result) {
        return result.findings().stream().map(SecretScanner.Finding::kind).collect(Collectors.toSet());
    }

    @Test
    void cleanMavenLogHasNoFindings() {
        String log = String.join("\n",
                "[INFO] Scanning for projects...",
                "[INFO] Downloading from central: https://repo.maven.apache.org/maven2/org/springframework/boot/spring-boot-starter/4.1.3/spring-boot-starter-4.1.3.pom (2.7 kB at 57 kB/s)",
                "[INFO] Tests run: 14, Failures: 0, Errors: 0, Skipped: 0",
                "Run actions/checkout@v4",
                "git remote add origin https://github.com/octocat/Hello-World",
                "[INFO] BUILD SUCCESS");
        SecretScanner.ScanResult result = scanner.scanText(log);
        assertEquals(6, result.linesScanned());
        assertTrue(result.findings().isEmpty());
        assertFalse(result.quarantine());
        assertFalse(result.needsReview());
    }

    @Test
    void detectsBothGitHubTokenFormats() {
        SecretScanner.ScanResult result = scanner.scanText("a " + githubToken() + "\nb " + fineGrainedToken() + "\n");
        assertEquals(2, result.highCount());
        assertEquals(Set.of(SecretScanner.Kind.GITHUB_TOKEN), kinds(result));
        assertTrue(result.quarantine());
    }

    @Test
    void detectsAwsAccessKeyId() {
        SecretScanner.ScanResult result = scanner.scanText("aws_key " + awsKey());
        assertEquals(Set.of(SecretScanner.Kind.AWS_ACCESS_KEY_ID), kinds(result));
        assertTrue(result.quarantine());
    }

    @Test
    void detectsPrivateKeyBlocks() {
        String pgp = "-----BEGIN " + "PGP PRIVATE KEY BLOCK-----";
        SecretScanner.ScanResult result = scanner.scanText(privateKeyHeader() + "\n" + pgp);
        assertEquals(2, result.highCount());
        assertEquals(Set.of(SecretScanner.Kind.PRIVATE_KEY_BLOCK), kinds(result));
    }

    @Test
    void jwtNeedsReviewButDoesNotQuarantine() {
        SecretScanner.ScanResult result = scanner.scanText("session " + jwt());
        assertEquals(Set.of(SecretScanner.Kind.JWT), kinds(result));
        assertFalse(result.quarantine());
        assertTrue(result.needsReview());
    }

    @Test
    void detectsUrlWithEmbeddedPassword() {
        SecretScanner.ScanResult result = scanner.scanText("git clone " + urlWithCredentials());
        assertEquals(Set.of(SecretScanner.Kind.URL_CREDENTIALS), kinds(result));
        assertTrue(result.quarantine());
    }

    @Test
    void genericAssignmentNeedsReviewButDoesNotQuarantine() {
        SecretScanner.ScanResult result = scanner.scanText("api_key=" + genericValue());
        assertEquals(Set.of(SecretScanner.Kind.GENERIC_SECRET), kinds(result));
        assertFalse(result.quarantine());
        assertTrue(result.needsReview());
    }

    @Test
    void placeholdersAndMaskedValuesAreIgnored() {
        String log = String.join("\n",
                "password=********",
                "token: ${{ secrets.GITHUB_TOKEN }}",
                "secret=" + "a".repeat(20),
                "git fetch https://x-access-token:***@github.com/octocat/Hello-World",
                "API_KEY=changeme-placeholder-value");
        SecretScanner.ScanResult result = scanner.scanText(log);
        assertTrue(result.findings().isEmpty());
        assertFalse(result.quarantine());
        assertFalse(result.needsReview());
    }

    @Test
    void reportsLineNumbers() {
        SecretScanner.ScanResult result = scanner.scanText("clean\nclean\nleak " + githubToken() + "\nclean");
        assertEquals(4, result.linesScanned());
        assertEquals(1, result.findings().size());
        assertEquals(3, result.findings().get(0).line());
    }

    @Test
    void resultNeverContainsTheSecret() {
        String token = githubToken();
        SecretScanner.ScanResult result = scanner.scanText("a\n" + token + "\n");
        String text = result.toString();
        assertFalse(text.contains(token));
        assertFalse(text.contains("aB3aB3"));
        assertTrue(text.contains("GITHUB_TOKEN"));
    }

    @Test
    void redactsKnownFormatsAndKeepsSurroundingText() {
        String token = githubToken();
        String out = scanner.redact("export TOKEN=" + token + " done");
        assertFalse(out.contains(token));
        assertTrue(out.contains("[REDACTED:GITHUB_TOKEN]"));
        assertTrue(out.startsWith("export TOKEN="));
        assertTrue(out.endsWith(" done"));
        assertEquals("plain text", scanner.redact("plain text"));
    }

    @Test
    void redactsGenericValueButKeepsTheKeyName() {
        String out = scanner.redact("api_key=" + genericValue() + " end");
        assertEquals("api_key=[REDACTED:GENERIC_SECRET] end", out);
    }

    @Test
    void findsATokenAcrossTheWindowBoundaryExactlyOnce() {
        String line = "x".repeat(SecretScanner.WINDOW - 11) + " " + githubToken() + " tail";
        SecretScanner.ScanResult result = scanner.scanText(line);
        assertEquals(1, result.linesScanned());
        assertEquals(1, result.highCount());
        assertEquals(1, result.findings().size());
    }

    @Test
    void hugeLineScansQuickly() {
        String huge = "a".repeat(3_000_000);
        assertTimeoutPreemptively(Duration.ofSeconds(30), () -> {
            SecretScanner.ScanResult result = scanner.scanText(huge);
            assertEquals(1, result.linesScanned());
            assertFalse(result.quarantine());
        });
    }

    @Test
    void scansGzipFilesAndToleratesInvalidUtf8() throws IOException {
        Path file = temp.resolve("log.gz");
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(file))) {
            out.write("line1\n".getBytes(UTF_8));
            out.write(new byte[] {(byte) 0xff, (byte) 0xfe, '\n'});
            out.write(("leak " + githubToken() + "\n").getBytes(UTF_8));
        }
        SecretScanner.ScanResult result = scanner.scanGzip(file);
        assertEquals(3, result.linesScanned());
        assertEquals(1, result.findings().size());
        assertEquals(3, result.findings().get(0).line());
        assertTrue(result.quarantine());
    }

    @Test
    void capsStoredFindingsButKeepsCounting() {
        String text = (githubToken() + "\n").repeat(1500);
        SecretScanner.ScanResult result = scanner.scanText(text);
        assertEquals(1500, result.linesScanned());
        assertEquals(1500, result.highCount());
        assertEquals(SecretScanner.MAX_FINDINGS, result.findings().size());
        assertTrue(result.findingsTruncated());
    }

    @Test
    void emptyInputHasNoFindings() {
        assertEquals(0, scanner.scanText("").linesScanned());
        assertEquals(2, scanner.scanText("\n\n").linesScanned());
        assertTrue(scanner.scanText("").findings().isEmpty());
    }
}