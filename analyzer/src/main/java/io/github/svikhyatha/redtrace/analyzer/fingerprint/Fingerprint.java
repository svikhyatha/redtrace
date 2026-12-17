package io.github.svikhyatha.redtrace.analyzer.fingerprint;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Fingerprint of a failure: SHA-256 (lowercase hex) of the normalized evidence lines joined with
 * a line feed. Built from evidence lines only, never the whole log. The failure class is not part
 * of it. No evidence means no fingerprint (empty), so unrelated failures are never grouped
 * together just because both have nothing to show.
 */
public final class Fingerprint {
    private Fingerprint() {}

    /** Normalized, stripped, non-empty evidence lines joined with a line feed. */
    public static String canonicalText(List<String> evidenceLines) {
        Objects.requireNonNull(evidenceLines, "evidenceLines");
        List<String> kept = new ArrayList<>();
        for (String line : evidenceLines) {
            String n = Normalizer.normalize(line).strip();
            if (!n.isEmpty()) {
                kept.add(n);
            }
        }
        return String.join("\n", kept);
    }

    public static Optional<String> of(List<String> evidenceLines) {
        String text = canonicalText(evidenceLines);
        if (text.isEmpty()) {
            return Optional.empty();
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return Optional.of(HexFormat.of().formatHex(digest));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
