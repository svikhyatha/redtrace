package io.github.svikhyatha.redtrace.harvester;

import io.github.svikhyatha.redtrace.githubclient.GitHubPaths;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** Command-line options. Error messages never echo option values, only option names. */
record HarvestOptions(
        String owner,
        String repo,
        int maxRuns,
        int maxApiRequests,
        Path dataDir,
        Optional<String> tokenEnv,
        Duration maxRateLimitWait,
        long maxLogBytes) {

    static final String USAGE = String.join("\n",
            "Usage: java -jar harvester.jar --repo OWNER/NAME --data-dir PATH [options]",
            "  --max-runs N                 failed runs to collect (1-100, default 10)",
            "  --max-requests N             stop after N GitHub API requests (default 40)",
            "  --max-rate-wait-minutes N    longest rate-limit wait before stopping (0-120, default 2)",
            "  --max-log-mb N               skip logs larger than N megabytes (1-512, default 64)",
            "  --token-env NAME             read a GitHub token from this environment variable (default: no token)");

    private static final Set<String> FLAGS = Set.of(
            "--repo", "--data-dir", "--max-runs", "--max-requests", "--max-rate-wait-minutes", "--max-log-mb",
            "--token-env");
    private static final Pattern ENV_NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
    private static final Pattern FLAG_SHAPE = Pattern.compile("--[a-z-]{1,30}");

    static HarvestOptions parse(String[] args) {
        Map<String, String> values = new HashMap<>();
        for (int i = 0; i < args.length; i += 2) {
            String flag = args[i];
            if (!FLAGS.contains(flag)) {
                throw new IllegalArgumentException(
                        "Unknown option" + (FLAG_SHAPE.matcher(flag).matches() ? ": " + flag : ""));
            }
            if (i + 1 >= args.length) {
                throw new IllegalArgumentException("Missing value for " + flag);
            }
            if (values.put(flag, args[i + 1]) != null) {
                throw new IllegalArgumentException("Option given twice: " + flag);
            }
        }

        String repoArg = values.get("--repo");
        if (repoArg == null) {
            throw new IllegalArgumentException("--repo is required");
        }
        int slash = repoArg.indexOf('/');
        if (slash <= 0 || slash != repoArg.lastIndexOf('/') || slash == repoArg.length() - 1) {
            throw new IllegalArgumentException("--repo must look like OWNER/NAME");
        }
        String owner = repoArg.substring(0, slash);
        String repo = repoArg.substring(slash + 1);
        GitHubPaths.repository(owner, repo);

        String dataDir = values.get("--data-dir");
        if (dataDir == null || dataDir.isBlank()) {
            throw new IllegalArgumentException("--data-dir is required");
        }

        Optional<String> tokenEnv = Optional.ofNullable(values.get("--token-env"));
        if (tokenEnv.isPresent() && !ENV_NAME.matcher(tokenEnv.get()).matches()) {
            throw new IllegalArgumentException("--token-env must be an environment variable name");
        }

        return new HarvestOptions(
                owner,
                repo,
                number(values, "--max-runs", 10, 1, 100),
                number(values, "--max-requests", 40, 1, 100_000),
                Path.of(dataDir).toAbsolutePath().normalize(),
                tokenEnv,
                Duration.ofMinutes(number(values, "--max-rate-wait-minutes", 2, 0, 120)),
                number(values, "--max-log-mb", 64, 1, 512) * 1024L * 1024L);
    }

    private static int number(Map<String, String> values, String flag, int fallback, int min, int max) {
        String text = values.get(flag);
        if (text == null) {
            return fallback;
        }
        try {
            int value = Integer.parseInt(text);
            if (value < min || value > max) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(flag + " must be a whole number from " + min + " to " + max);
        }
    }
}