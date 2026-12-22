package io.github.svikhyatha.redtrace.github;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;

/**
 * The short JSON Web Token a GitHub App signs with its private key (RS256) to ask for an installation token.
 * Plain Java, no JWT library.
 */
final class AppJwt {
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    // DER of the algorithm part of a PKCS#8 key: rsaEncryption with NULL parameters.
    private static final byte[] RSA_ALGORITHM = {0x30, 0x0d, 0x06, 0x09, 0x2a, (byte) 0x86, 0x48, (byte) 0x86,
            (byte) 0xf7, 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00};

    private AppJwt() {
    }

    /** Valid from a minute ago (clock drift) for 9 minutes; GitHub allows at most 10. */
    static String create(String appId, PrivateKey key, Instant now) {
        String header = B64.encodeToString("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        long iat = now.getEpochSecond() - 60;
        String claims = "{\"iat\":" + iat + ",\"exp\":" + (iat + 600) + ",\"iss\":\"" + digits(appId) + "\"}";
        String unsigned = header + "." + B64.encodeToString(claims.getBytes(StandardCharsets.UTF_8));
        try {
            Signature rsa = Signature.getInstance("SHA256withRSA");
            rsa.initSign(key);
            rsa.update(unsigned.getBytes(StandardCharsets.US_ASCII));
            return unsigned + "." + B64.encodeToString(rsa.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("could not sign the GitHub App JWT", e);
        }
    }

    /**
     * Reads a PEM RSA private key: "BEGIN RSA PRIVATE KEY" (PKCS#1, what GitHub gives) or "BEGIN PRIVATE KEY"
     * (PKCS#8). Literal \n sequences count as line breaks, for hosts that keep secrets on one line.
     * Error messages never contain the key.
     */
    static PrivateKey parsePrivateKey(String pem) {
        String text = pem.replace("\\n", "\n").strip();
        boolean pkcs1 = text.startsWith("-----BEGIN RSA PRIVATE KEY-----");
        if (!pkcs1 && !text.startsWith("-----BEGIN PRIVATE KEY-----")) {
            throw new IllegalArgumentException("the GitHub App private key is not a PEM RSA private key");
        }
        String base64 = text.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        try {
            byte[] der = Base64.getDecoder().decode(base64);
            byte[] pkcs8 = pkcs1 ? wrapPkcs1(der) : der;
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(pkcs8));
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw new IllegalArgumentException("the GitHub App private key could not be read");
        }
    }

    /** PKCS#8 = SEQUENCE { INTEGER 0, rsaEncryption, OCTET STRING { PKCS#1 key } }. */
    static byte[] wrapPkcs1(byte[] pkcs1) {
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes(new byte[] {0x02, 0x01, 0x00});
        body.writeBytes(RSA_ALGORITHM);
        body.write(0x04);
        body.writeBytes(length(pkcs1.length));
        body.writeBytes(pkcs1);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x30);
        out.writeBytes(length(body.size()));
        out.writeBytes(body.toByteArray());
        return out.toByteArray();
    }

    private static byte[] length(int n) {
        if (n < 0x80) {
            return new byte[] {(byte) n};
        }
        if (n < 0x100) {
            return new byte[] {(byte) 0x81, (byte) n};
        }
        if (n < 0x10000) {
            return new byte[] {(byte) 0x82, (byte) (n >> 8), (byte) n};
        }
        return new byte[] {(byte) 0x83, (byte) (n >> 16), (byte) (n >> 8), (byte) n};
    }

    private static String digits(String appId) {
        String id = appId.strip();
        if (!id.matches("\\d+")) {
            throw new IllegalArgumentException("the GitHub App id must be a number");
        }
        return id;
    }
}
