package io.github.svikhyatha.redtrace.githubclient;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class LogLocationPolicyTest {

    private final LogLocationPolicy strict = LogLocationPolicy.strict();
    private final LogLocationPolicy testing = LogLocationPolicy.allowLoopbackForTests();

    private static Optional<String> check(LogLocationPolicy policy, String url) {
        return policy.violation(URI.create(url));
    }

    @Test
    void strictAcceptsPublicHttps() {
        assertTrue(check(strict, "https://productionresultssa1.blob.core.windows.net/x?sig=1").isEmpty());
        assertTrue(check(strict, "https://8.8.8.8/x").isEmpty());
    }

    @Test
    void strictRejectsPlainHttp() {
        assertTrue(check(strict, "http://example.com/x").isPresent());
    }

    @Test
    void strictRejectsUserInfo() {
        assertTrue(check(strict, "https://user:pw@example.com/x").isPresent());
    }

    @Test
    void strictRejectsLocalNames() {
        for (String url : new String[] {
            "https://localhost/x", "https://foo.localhost/x", "https://printer.local/x", "https://db.internal/x"
        }) {
            assertTrue(check(strict, url).isPresent(), url);
        }
    }

    @Test
    void strictRejectsPrivateAndLoopbackLiterals() {
        for (String url : new String[] {
            "https://127.0.0.1/x", "https://10.1.2.3/x", "https://192.168.0.5/x", "https://172.16.0.1/x",
            "https://169.254.169.254/latest", "https://100.64.0.1/x", "https://0.0.0.0/x",
            "https://[::1]/x", "https://[fd00::1]/x", "https://[fe80::1]/x"
        }) {
            assertTrue(check(strict, url).isPresent(), url);
        }
    }

    @Test
    void testPolicyAllowsOnlyLoopback() {
        assertTrue(check(testing, "http://127.0.0.1:8080/x").isEmpty());
        assertTrue(check(testing, "http://localhost:8080/x").isEmpty());
        assertTrue(check(testing, "http://10.0.0.1/x").isPresent());
        assertTrue(check(testing, "http://example.com/x").isPresent());
    }

    @Test
    void reasonNeverEchoesTheUrl() {
        String reason = check(strict, "http://example.com/x?sig=SECRET-SIGNATURE").orElseThrow();
        assertFalse(reason.contains("SECRET-SIGNATURE"));
        assertFalse(reason.contains("example.com"));
    }

    @Test
    void rejectsRelativeAndNullLocations() {
        assertTrue(check(strict, "/relative/path").isPresent());
        assertTrue(strict.violation(null).isPresent());
    }
}