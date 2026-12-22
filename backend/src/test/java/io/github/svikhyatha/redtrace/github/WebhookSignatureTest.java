package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class WebhookSignatureTest {
    private static final byte[] BODY = "Hello, World!".getBytes(StandardCharsets.UTF_8);
    // The example from GitHub's documentation on validating webhook deliveries.
    private static final String SECRET = "It's a Secret to Everybody";
    private static final String GOOD = "sha256=757107ea0eb2509fc211221cce984b8a37570b6d7586c22c46f4379c8b043e17";

    @Test
    void gitHubsDocumentedExampleIsValid() {
        assertTrue(WebhookSignature.valid(SECRET, BODY, GOOD));
    }

    @Test
    void anyChangeMakesItInvalid() {
        assertFalse(WebhookSignature.valid(SECRET, "Hello, World?".getBytes(StandardCharsets.UTF_8), GOOD));
        assertFalse(WebhookSignature.valid("another secret", BODY, GOOD));
        assertFalse(WebhookSignature.valid(SECRET, BODY, GOOD.substring(0, GOOD.length() - 1) + "0"));
        assertFalse(WebhookSignature.valid(SECRET, BODY, GOOD.substring(0, GOOD.length() - 2)));
    }

    @Test
    void missingOrMalformedHeadersAreInvalid() {
        assertFalse(WebhookSignature.valid(SECRET, BODY, null));
        assertFalse(WebhookSignature.valid(SECRET, BODY, ""));
        assertFalse(WebhookSignature.valid(SECRET, BODY, "sha256="));
        assertFalse(WebhookSignature.valid(SECRET, BODY, "sha1=757107ea0eb2509fc211221cce984b8a37570b6d"));
        assertFalse(WebhookSignature.valid(SECRET, BODY, "sha256=not-hex"));
        assertFalse(WebhookSignature.valid(SECRET, BODY, GOOD.substring(7)));
    }

    @Test
    void anEmptySecretAcceptsNothing() {
        assertFalse(WebhookSignature.valid("", BODY, GOOD));
        assertFalse(WebhookSignature.valid(null, BODY, GOOD));
    }
}
