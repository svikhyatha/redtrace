package io.github.svikhyatha.redtrace.harvester;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Looks for secrets in CI logs. A finding records only the kind, confidence and line number, never the
 * matched text. HIGH confidence findings (specific token formats, private key headers, URLs with
 * passwords) mean the log must be quarantined; MEDIUM findings (JWTs, bearer tokens, signed URL
 * parameters, keyword plus high-entropy value) mean it needs review. Known limits: unknown token
 * formats, obfuscated values and secrets split across lines are not found; the MEDIUM rules are noisy
 * and their thresholds are untuned.
 */
public final class SecretScanner {

    /** Lines longer than this are scanned in overlapping windows. */
    static final int WINDOW = 65_536;

    static final int OVERLAP = 512;

    /** Only this many findings are stored; counting continues beyond it. */
    static final int MAX_FINDINGS = 1000;

    private static final double MIN_ENTROPY_BITS = 3.5;
    private static final int MIN_SECRET_LENGTH = 16;
    private static final List<String> PLACEHOLDER_WORDS = List.of("example", "changeme", "placeholder", "redacted");

    public enum Kind {
        GITHUB_TOKEN,
        AWS_ACCESS_KEY_ID,
        PRIVATE_KEY_BLOCK,
        SLACK_TOKEN,
        URL_CREDENTIALS,
        JWT,
        BEARER_TOKEN,
        SIGNED_URL_PARAMETER,
        GENERIC_SECRET
    }

    public enum Confidence {
        HIGH,
        MEDIUM
    }

    /** Where a finding is. Deliberately has no field for the matched text. */
    public record Finding(Kind kind, Confidence confidence, long line) {
    }

    public record ScanResult(
            long linesScanned, int highCount, int mediumCount, List<Finding> findings, boolean findingsTruncated) {

        public ScanResult {
            findings = List.copyOf(findings);
        }

        /** True when a HIGH confidence secret was found: the log must not leave the local raw folder. */
        public boolean quarantine() {
            return highCount > 0;
        }

        /** True when only MEDIUM findings exist: a person should look before the log is used or published. */
        public boolean needsReview() {
            return mediumCount > 0;
        }
    }

    private record Rule(Kind kind, Confidence confidence, Pattern pattern, int redactGroup, boolean checkEntropy) {
    }

    private static Rule rule(Kind kind, Confidence confidence, String regex, int redactGroup, boolean checkEntropy) {
        return new Rule(kind, confidence, Pattern.compile(regex), redactGroup, checkEntropy);
    }

    private static final List<Rule> RULES = List.of(
            rule(Kind.GITHUB_TOKEN, Confidence.HIGH, "\\b(?:ghp|gho|ghu|ghs|ghr)_[A-Za-z0-9]{36,255}\\b", 0, false),
            rule(Kind.GITHUB_TOKEN, Confidence.HIGH, "\\bgithub_pat_[A-Za-z0-9_]{22,255}", 0, false),
            rule(Kind.AWS_ACCESS_KEY_ID, Confidence.HIGH, "\\b(?:AKIA|ASIA)[A-Z0-9]{16}\\b", 0, false),
            rule(Kind.PRIVATE_KEY_BLOCK, Confidence.HIGH, "-----BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY(?: BLOCK)?-----", 0, false),
            rule(Kind.SLACK_TOKEN, Confidence.HIGH, "\\bxox[abprs]-[A-Za-z0-9-]{10,}", 0, false),
            rule(Kind.URL_CREDENTIALS, Confidence.HIGH,
                    "\\bhttps?://[^\\s/:@]+:[A-Za-z0-9._~%!$&'()+,;=-]{6,}@[^\\s/]+", 0, false),
            rule(Kind.JWT, Confidence.MEDIUM,
                    "\\beyJ[A-Za-z0-9_-]{8,}\\.eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}", 0, false),
            rule(Kind.BEARER_TOKEN, Confidence.MEDIUM, "(?i)\\bbearer\\s+[A-Za-z0-9._~+/-]{20,}", 0, false),
            rule(Kind.SIGNED_URL_PARAMETER, Confidence.MEDIUM,
                    "(?i)[?&](?:sig|signature|x-amz-signature|x-amz-credential|access_token|token)=[A-Za-z0-9%_.~-]{16,}",
                    0, false),
            rule(Kind.GENERIC_SECRET, Confidence.MEDIUM,
                    "(?i)(?:password|passwd|pwd|secret|token|api[_-]?key|apikey|access[_-]?key|private[_-]?key|auth(?:orization)?)"
                            + "[A-Za-z0-9_-]*\\s*[=:]\\s*[\"']?([A-Za-z0-9+/_=.-]{16,})",
                    1, true));

    public ScanResult scanText(String text) {
        try (BufferedReader reader = new BufferedReader(new StringReader(text))) {
            return scan(reader);
        } catch (IOException e) {
            throw new IllegalStateException("Unexpected I/O failure while scanning in-memory text");
        }
    }

    /** Scans a gzipped log file line by line. Invalid UTF-8 bytes are replaced, not fatal. */
    public ScanResult scanGzip(Path file) throws IOException {
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file));
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            return scan(reader);
        }
    }

    private ScanResult scan(BufferedReader reader) throws IOException {
        List<Finding> findings = new ArrayList<>();
        int high = 0;
        int medium = 0;
        long lineNumber = 0;
        boolean truncated = false;
        String line;
        while ((line = reader.readLine()) != null) {
            lineNumber++;
            Set<String> seen = new HashSet<>();
            for (int start = 0; ; start += WINDOW - OVERLAP) {
                int end = Math.min(line.length(), start + WINDOW);
                String window = line.substring(start, end);
                for (Rule rule : RULES) {
                    Matcher matcher = rule.pattern().matcher(window);
                    while (matcher.find()) {
                        if (rule.checkEntropy() && !plausibleSecret(matcher.group(rule.redactGroup()))) {
                            continue;
                        }
                        String key = rule.kind().name() + "@" + (start + matcher.start(rule.redactGroup()));
                        if (!seen.add(key)) {
                            continue;
                        }
                        if (rule.confidence() == Confidence.HIGH) {
                            high++;
                        } else {
                            medium++;
                        }
                        if (findings.size() < MAX_FINDINGS) {
                            findings.add(new Finding(rule.kind(), rule.confidence(), lineNumber));
                        } else {
                            truncated = true;
                        }
                    }
                }
                if (end >= line.length()) {
                    break;
                }
            }
        }
        return new ScanResult(lineNumber, high, medium, findings, truncated);
    }

    /**
     * Replaces every match with [REDACTED:KIND]; for keyword rules only the value is replaced. Meant for
     * single lines or short text (it is not windowed).
     */
    public String redact(String text) {
        String result = text;
        for (Rule rule : RULES) {
            Matcher matcher = rule.pattern().matcher(result);
            StringBuilder out = new StringBuilder();
            int last = 0;
            while (matcher.find()) {
                if (rule.checkEntropy() && !plausibleSecret(matcher.group(rule.redactGroup()))) {
                    continue;
                }
                int from = matcher.start(rule.redactGroup());
                int to = matcher.end(rule.redactGroup());
                out.append(result, last, from).append("[REDACTED:").append(rule.kind()).append(']');
                last = to;
            }
            out.append(result, last, result.length());
            result = out.toString();
        }
        return result;
    }

    private static boolean plausibleSecret(String value) {
        if (value.length() < MIN_SECRET_LENGTH) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        for (String word : PLACEHOLDER_WORDS) {
            if (lower.contains(word)) {
                return false;
            }
        }
        return entropyBits(value) >= MIN_ENTROPY_BITS;
    }

    private static double entropyBits(String value) {
        Map<Character, Integer> counts = new HashMap<>();
        for (int i = 0; i < value.length(); i++) {
            counts.merge(value.charAt(i), 1, Integer::sum);
        }
        double bits = 0;
        for (int count : counts.values()) {
            double p = (double) count / value.length();
            bits -= p * (Math.log(p) / Math.log(2));
        }
        return bits;
    }
}