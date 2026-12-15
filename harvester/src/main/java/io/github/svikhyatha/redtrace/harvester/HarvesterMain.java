package io.github.svikhyatha.redtrace.harvester;

import io.github.svikhyatha.redtrace.githubclient.BudgetedRequester;
import io.github.svikhyatha.redtrace.githubclient.GitHubApiException;
import io.github.svikhyatha.redtrace.githubclient.GitHubClient;
import io.github.svikhyatha.redtrace.githubclient.GitHubClientConfig;
import io.github.svikhyatha.redtrace.githubclient.LogDownloader;
import io.github.svikhyatha.redtrace.githubclient.LogLocationPolicy;
import io.github.svikhyatha.redtrace.githubclient.RetryPolicy;
import io.github.svikhyatha.redtrace.githubclient.RetryingRequester;
import io.github.svikhyatha.redtrace.githubclient.Sleeper;
import io.github.svikhyatha.redtrace.githubclient.ThrottlingRequester;
import io.github.svikhyatha.redtrace.githubclient.WaitListener;
import java.io.PrintStream;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.function.Function;

/**
 * Collects failed GitHub Actions runs of one public repository. Exit codes: 0 finished, 1 error, 2 invalid
 * usage, 3 request budget reached, 4 stopped by a rate limit (runs 3 and 4 can simply be repeated).
 */
public final class HarvesterMain {

    private static final String USER_AGENT = "redtrace-harvester/0.1";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private HarvesterMain() {
    }

    static String banner() {
        return "redtrace-harvester 0.1";
    }

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err, System::getenv));
    }

    static int run(String[] args, PrintStream out, PrintStream err, Function<String, String> env) {
        return run(args, out, err, env, GitHubClientConfig.PUBLIC_API, LogLocationPolicy.strict());
    }

    static int run(
            String[] args,
            PrintStream out,
            PrintStream err,
            Function<String, String> env,
            URI baseUrl,
            LogLocationPolicy policy) {
        HarvestOptions options;
        try {
            options = HarvestOptions.parse(args);
        } catch (IllegalArgumentException e) {
            err.println("Error: " + e.getMessage());
            err.println(banner());
            err.println(HarvestOptions.USAGE);
            return 2;
        }

        Optional<String> token = Optional.empty();
        if (options.tokenEnv().isPresent()) {
            String value = env.apply(options.tokenEnv().get());
            if (value == null || value.isBlank()) {
                err.println("Error: environment variable " + options.tokenEnv().get() + " is not set or is empty");
                return 2;
            }
            token = Optional.of(value.trim());
        }
        Optional<String> tokenValue = token;

        WaitListener listener = event -> err.println("Waiting " + event.delay().toSeconds() + " s ("
                + event.reason() + ") before the next request to " + event.path());
        GitHubClient client = new GitHubClient(new GitHubClientConfig(
                baseUrl, GitHubClientConfig.DEFAULT_API_VERSION, USER_AGENT, () -> tokenValue, Duration.ofSeconds(30)));
        BudgetedRequester budget = new BudgetedRequester(client::get, options.maxApiRequests());
        RetryPolicy retryPolicy = new RetryPolicy(
                5,
                Duration.ofMillis(500),
                Duration.ofSeconds(30),
                Duration.ofSeconds(60),
                options.maxRateLimitWait(),
                Duration.ofSeconds(1));
        RetryingRequester retrying = new RetryingRequester(budget, retryPolicy, listener);
        ThrottlingRequester api = new ThrottlingRequester(
                retrying, 3, Duration.ofSeconds(1), options.maxRateLimitWait(), Clock.systemUTC(), Sleeper.SYSTEM, listener);
        LogDownloader downloader = new LogDownloader(api, policy, options.maxLogBytes(), 3, Duration.ofSeconds(30));
        ArtifactStore store = new ArtifactStore(options.dataDir());
        Clock clock = Clock.systemUTC();
        RepoHarvester harvester = new RepoHarvester(
                api, downloader, new SecretScanner(), store, clock, GitHubClientConfig.DEFAULT_API_VERSION, out::println);

        HarvestSummary summary;
        try {
            summary = harvester.harvest(options.owner(), options.repo(), options.maxRuns());
        } catch (GitHubApiException e) {
            err.println("Error: " + e.getMessage());
            return 1;
        } catch (RuntimeException e) {
            err.println("Error: " + e.getClass().getSimpleName() + ": " + e.getMessage());
            return 1;
        }
        summary.apiRequests = budget.count();
        summary.blobRequests = downloader.blobRequests();

        String report = summary.report();
        out.println();
        out.print(report);
        Path reportFile = store.reportFile(STAMP.format(clock.instant()));
        store.writeIfAbsent(reportFile, report);
        out.println("Report: " + reportFile);
        return summary.exitCode();
    }
}