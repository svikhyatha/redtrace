package io.github.svikhyatha.redtrace.analyzer.fingerprint;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Normalizes one evidence line for fingerprinting. Conservative: only genuinely volatile data is
 * replaced, and each rule is an explicit pattern anchored to context. Never touched: repo-relative
 * and project paths, module names, class/test/method names, exception names, plugin goals,
 * artifact coordinates and versions, HTTP and exit codes, line numbers, ports, configured limits.
 */
public final class Normalizer {
    private record Rule(Pattern pattern, String replacement) {
        static Rule of(String regex, String replacement) {
            return new Rule(Pattern.compile(regex), replacement);
        }
    }

    private static final String HEX = "[0-9a-fA-F]";

    /** Applied in this order. */
    private static final List<Rule> RULES = List.of(
            // ANSI color codes
            Rule.of("\u001B\\[[0-9;]*m", ""),
            // timestamps: full date and time, then bare times of day
            Rule.of("\\d{4}-\\d\\d-\\d\\d[T ]\\d\\d:\\d\\d:\\d\\d(?:[.,]\\d+)?(?:Z|[+-]\\d\\d:?\\d\\d)?", "<TS>"),
            Rule.of("(?<![\\d:.])\\d\\d:\\d\\d:\\d\\d(?:[.,]\\d+)?(?![\\d:])", "<TS>"),
            // measured durations in known report formats (not configured limits like "30000 ms")
            Rule.of("(Time elapsed:|Total time:)(\\s*)\\d[\\d.,:]*\\s*(?:ms|sec|min|s|h)\\b", "$1$2<DUR>"),
            // commit SHAs, only after a commit-like marker (checksums such as sha256: stay)
            Rule.of("(?i)(commit[ :=/]+|\\bsha[ :=]+|/commit/|@|\\bHEAD[ :=]+|\\bHEAD is now at )[0-9a-f]{40}\\b", "$1<SHA>"),
            Rule.of("(?i)(commit[ :=]+|/commit/|\\bHEAD is now at )(?=[0-9a-f]*\\d)[0-9a-f]{7,39}\\b", "$1<SHA>"),
            // GitHub run, job and attempt ids, only in named contexts
            Rule.of("(/actions/runs/)\\d+", "$1<ID>"),
            Rule.of("(/jobs?/)\\d{6,}", "$1<ID>"),
            Rule.of("(/attempts/)\\d+", "$1<ID>"),
            Rule.of("(?i)\\b(run_id|job_id|run_attempt|GITHUB_RUN_ID|GITHUB_RUN_ATTEMPT|GITHUB_JOB_ID)([:= ]+)\\d+", "$1$2<ID>"),
            // random temporary names (project paths are never touched)
            Rule.of("(_temp[/\\\\])" + HEX + "{8}-" + HEX + "{4}-" + HEX + "{4}-" + HEX + "{4}-" + HEX + "{12}", "$1<TMP>"),
            Rule.of("\\bjunit\\d{8,}", "junit<TMP>"),
            Rule.of("\\btmp\\.[A-Za-z0-9]{6,}\\b", "tmp.<TMP>"),
            Rule.of("\\bsurefire\\d{8,}", "surefire<TMP>"),
            // memory addresses and Java identity hashes
            Rule.of("\\b0x" + HEX + "{10,}\\b", "0x<ADDR>"),
            Rule.of("((?:[A-Za-z_$][\\w$]*\\.)+[A-Za-z_$][\\w$]*|\\[[A-Z])@[0-9a-f]{5,8}(?![\\w-])(?!\\.[A-Za-z])", "$1@<HASH>"));

    private Normalizer() {}

    public static String normalize(String line) {
        Objects.requireNonNull(line, "line");
        String s = line;
        for (Rule r : RULES) {
            s = r.pattern().matcher(s).replaceAll(r.replacement());
        }
        return s;
    }
}
