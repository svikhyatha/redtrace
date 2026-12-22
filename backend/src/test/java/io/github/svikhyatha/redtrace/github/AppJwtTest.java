package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AppJwtTest {
    static KeyPair keys;

    @BeforeAll
    static void makeKey() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        keys = g.generateKeyPair();
    }

    static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n" + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der)
                + "\n-----END " + type + "-----\n";
    }

    /** Java writes PKCS#8. The PKCS#1 key GitHub hands out is its last part, after a 26-byte header. */
    static byte[] pkcs1() {
        byte[] pkcs8 = keys.getPrivate().getEncoded();
        assertEquals(0x04, pkcs8[22]);
        return Arrays.copyOfRange(pkcs8, 26, pkcs8.length);
    }

    @Test
    void wrappingPkcs1GivesBackTheSamePkcs8() {
        assertArrayEquals(keys.getPrivate().getEncoded(), AppJwt.wrapPkcs1(pkcs1()));
    }

    @Test
    void bothPemFormsAndOneLineFormAreRead() {
        assertEquals(keys.getPrivate(), AppJwt.parsePrivateKey(pem("PRIVATE KEY", keys.getPrivate().getEncoded())));
        String gitHubForm = pem("RSA PRIVATE KEY", pkcs1());
        assertEquals(keys.getPrivate(), AppJwt.parsePrivateKey(gitHubForm));
        assertEquals(keys.getPrivate(), AppJwt.parsePrivateKey(gitHubForm.replace("\n", "\\n")));
        assertEquals(keys.getPrivate(), AppJwt.parsePrivateKey(gitHubForm.replace("\n", "\r\n")));
    }

    @Test
    void badKeysFailWithoutShowingTheKey() {
        String broken = "-----BEGIN RSA PRIVATE KEY-----\nTOPSECRETbutbroken\n-----END RSA PRIVATE KEY-----";
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> AppJwt.parsePrivateKey(broken));
        assertFalse(e.getMessage().contains("TOPSECRET"));
        assertThrows(IllegalArgumentException.class, () -> AppJwt.parsePrivateKey("not a key"));
        assertThrows(IllegalArgumentException.class,
                () -> AppJwt.parsePrivateKey(pem("EC PRIVATE KEY", keys.getPrivate().getEncoded())));
    }

    @Test
    void theJwtIsSignedWithTheKeyAndHasTheRightClaims() throws Exception {
        Instant now = Instant.parse("2026-12-22T10:00:00Z");
        String jwt = AppJwt.create(" 123456 ", keys.getPrivate(), now);
        String[] parts = jwt.split("\\.");
        assertEquals(3, parts.length);

        Signature rsa = Signature.getInstance("SHA256withRSA");
        rsa.initVerify(keys.getPublic());
        rsa.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertTrue(rsa.verify(Base64.getUrlDecoder().decode(parts[2])));

        JsonMapper json = new JsonMapper();
        JsonNode header = json.readTree(Base64.getUrlDecoder().decode(parts[0]));
        assertEquals("RS256", header.path("alg").asString());
        JsonNode claims = json.readTree(Base64.getUrlDecoder().decode(parts[1]));
        assertEquals("123456", claims.path("iss").asString());
        assertEquals(now.getEpochSecond() - 60, claims.path("iat").asLong());
        assertEquals(now.getEpochSecond() + 540, claims.path("exp").asLong());
    }

    @Test
    void anAppIdThatIsNotANumberIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> AppJwt.create("12\",\"x", keys.getPrivate(), Instant.now()));
    }
}
