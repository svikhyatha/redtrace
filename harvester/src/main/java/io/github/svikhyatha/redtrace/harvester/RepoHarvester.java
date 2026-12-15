package io.github.svikhyatha.redtrace.harvester;

import io.github.svikhyatha.redtrace.githubclient.GitHubApiException;
import io.github.svikhyatha.redtrace.githubclient.GitHubPaths;
import io.github.svikhyatha.redtrace.githubclient.GitHubRequester;
import io.github.svikhyatha.redtrace.githubclient.GitHubResponse;
import io.github.svikhyatha.redtrace.githubclient.LogDownloadResult;
import io.github.svikhyatha.redtrace.githubclient.LogDownloader;
import io.github.svikhyatha.redtrace.githubclient.LogStatus;
import io.github.svikhyatha.redtrace.githubclient.RequestBudgetExceededException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Collects the failed runs of one repository: repository facts, run objects, job lists and the logs of
 * failed jobs. Safe to run again: anything already stored is reused without a request, so a run that was
 * stopped (budget, rate limit, crash) simply continues. A log is finished when its .meta.json exists.
 */
final class RepoHarvester {

    private static final Set<String> FAILED_JOB_CONCLUSIONS = Set.of("failure", "timed_out");

    private final GitHubRequester api;
    private final LogDownloader logs;
    private final SecretScanner scanner;
    private final ArtifactStore store;
    private final Clock clock;
    private final String apiVersion;
    private final Consumer<String> progress;

    RepoHarvester(
            GitHubRequester api,
            LogDownloader logs,
            SecretScanner scanner,
            ArtifactStore store,
            Clock clock,
            String apiVersion,
            Consumer<String> progress) {
        this.api = Objects.requireNonNull(api, "api");
        this.logs = Objects.requireNonNull(logs, "logs");
        this.scanner = Objects.requireNonNull(scanner, "scanner");
        this.store = Objects.requireNonNull(store, "store");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.apiVersion = Objects.requireNonNull(apiVersion, "apiVersion");
        this.progress = Objects.requireNonNull(progress, "progress");
    }

    /**
     * Budget and rate-limit stops end the harvest cleanly (see the summary). Other failures propagate,
     * including NotFound for an unknown repository.
     */
    HarvestSummary harvest(String owner, String repo, int maxRuns) {
        if (maxRuns < 1 || maxRuns > 100) {
            throw new IllegalArgumentException("maxRuns must be between 1 and 100");
        }
        HarvestSummary summary = new HarvestSummary();
        try {
            harvestInto(summary, owner, repo, maxRuns);
        } catch (RequestBudgetExceededException e) {
            summary.stoppedEarly = "request budget of " + e.maxRequests() + " requests reached; run again to continue";
            summary.budgetStop = true;
        } catch (GitHubApiException.RateLimited e) {
            summary.stoppedEarly = "rate limited"
                    + e.resetAt().map(reset -> " (resets at " + reset + ")").orElse("")
                    + "; run again later to continue";
        }
        return summary;
    }

    private void harvestInto(HarvestSummary s, String owner, String repo, int maxRuns) {
        GitHubResponse repoResponse = api.get(GitHubPaths.repository(owner, repo));
        recordRate(s, repoResponse);
        Map<String, Object> repoObject = Json.parseObject(repoResponse.body(), "repository");
        long repoId = Json.requirePositiveLong(repoObject, "id", "repository");
        s.repoId = repoId;
        s.repoFullName = Json.string(repoObject.get("full_name"), owner + "/" + repo);
        Map<String, Object> license = Json.object(repoObject.get("license"));
        s.license = license == null ? "none" : Json.string(license.get("spdx_id"), "unknown");
        s.privateRepo = Json.bool(repoObject.get("private"));
        s.fork = Json.bool(repoObject.get("fork"));
        s.archived = Json.bool(repoObject.get("archived"));
        store.writeIfAbsent(store.repoFile(repoId), repoResponse.body());
        progress.accept("repository " + s.repoFullName + " (id " + repoId + "), license " + s.license);

        GitHubResponse runsResponse = api.get(GitHubPaths.failedRuns(owner, repo, Math.min(100, maxRuns)));
        recordRate(s, runsResponse);
        Map<String, Object> runsObject = Json.parseObject(runsResponse.body(), "workflow runs");
        List<Object> runs = Json.array(runsObject.get("workflow_runs"), "workflow_runs");
        s.runsAvailable = Json.longOf(runsObject.get("total_count"), -1);
        s.runsListed = runs.size();

        for (Object item : runs) {
            if (s.runsProcessed >= maxRuns) {
                break;
            }
            Map<String, Object> run = Json.object(item);
            if (run == null) {
                throw new IllegalStateException("Unexpected entry in workflow_runs");
            }
            processRun(s, owner, repo, repoId, run);
        }
    }

    private void processRun(HarvestSummary s, String owner, String repo, long repoId, Map<String, Object> run) {
        long runId = Json.requirePositiveLong(run, "id", "workflow run");
        int attempt = (int) Math.max(1, Json.longOf(run.get("run_attempt"), 1));
        if (attempt > 1) {
            s.rerunsSeen++;
        }
        if (store.writeIfAbsent(store.runFile(repoId, runId, attempt), Json.write(run))) {
            s.runsNew++;
        } else {
            s.runsAlreadyStored++;
        }
        s.runsProcessed++;

        List<Object> jobs = loadJobs(s, owner, repo, repoId, runId, attempt);
        int failedHere = 0;
        for (Object item : jobs) {
            Map<String, Object> job = Json.object(item);
            if (job == null) {
                throw new IllegalStateException("Unexpected entry in jobs");
            }
            if (!FAILED_JOB_CONCLUSIONS.contains(Json.string(job.get("conclusion"), ""))) {
                continue;
            }
            failedHere++;
            s.failedJobs++;
            harvestLog(s, owner, repo, repoId, runId, attempt, job);
        }
        progress.accept("run " + runId + " attempt " + attempt + ": " + failedHere + " failed job(s)");
    }

    private List<Object> loadJobs(
            HarvestSummary s, String owner, String repo, long repoId, long runId, int attempt) {
        Path file = store.jobsFile(repoId, runId, attempt);
        boolean fetched = false;
        String body;
        if (store.exists(file)) {
            body = store.read(file);
        } else {
            GitHubResponse response;
            try {
                response = api.get(GitHubPaths.runAttemptJobs(owner, repo, runId, attempt));
            } catch (GitHubApiException.NotFound e) {
                s.jobsMissing++;
                progress.accept("run " + runId + " attempt " + attempt + ": jobs not found (HTTP " + e.status() + ")");
                return List.of();
            }
            recordRate(s, response);
            body = response.body();
            fetched = true;
        }
        Map<String, Object> jobsObject = Json.parseObject(body, "jobs");
        List<Object> jobs = Json.array(jobsObject.get("jobs"), "jobs");
        if (Json.longOf(jobsObject.get("total_count"), jobs.size()) > jobs.size()) {
            s.jobsTruncated++;
        }
        if (fetched) {
            store.writeIfAbsent(file, body);
            s.jobsFetched++;
        } else {
            s.jobsReused++;
        }
        return jobs;
    }

    private void harvestLog(
            HarvestSummary s,
            String owner,
            String repo,
            long repoId,
            long runId,
            int attempt,
            Map<String, Object> job) {
        long jobId = Json.requirePositiveLong(job, "id", "job");
        if (store.exists(store.logMetaFile(repoId, jobId))) {
            s.logsAlreadyDone++;
            return;
        }
        if (s.logsBlocked) {
            s.logsSkippedBlocked++;
            return;
        }
        Path logFile = store.logFile(repoId, jobId);
        LogDownloadResult result;
        try {
            result = logs.download(GitHubPaths.jobLogs(owner, repo, jobId), logFile);
        } catch (GitHubApiException.Client e) {
            s.logsBlocked = true;
            s.logsBlockedStatus = e.status();
            s.logsBlockedDetail = e.getMessage() == null ? "" : e.getMessage();
            progress.accept("job " + jobId + ": log download refused (HTTP " + e.status()
                    + "); not trying further logs, metadata collection continues");
            return;
        }
        switch (result.status()) {
            case STORED, ALREADY_STORED -> keepStoredLog(s, repoId, runId, attempt, job, logFile, result);
            case FAILED -> {
                s.logsFailed++;
                progress.accept("job " + jobId + ": temporary failure (" + result.reason()
                        + "); it will be retried on the next run");
            }
            case EXPIRED -> {
                s.logsExpired++;
                recordMissingLog(repoId, runId, attempt, job, result);
            }
            case NOT_FOUND -> {
                s.logsNotFound++;
                recordMissingLog(repoId, runId, attempt, job, result);
            }
            case UNAVAILABLE -> {
                s.logsUnavailable++;
                recordMissingLog(repoId, runId, attempt, job, result);
            }
            case TOO_LARGE -> {
                s.logsTooLarge++;
                recordMissingLog(repoId, runId, attempt, job, result);
            }
        }
    }

    private void keepStoredLog(
            HarvestSummary s,
            long repoId,
            long runId,
            int attempt,
            Map<String, Object> job,
            Path logFile,
            LogDownloadResult result) {
        long jobId = Json.requirePositiveLong(job, "id", "job");
        long compressedBytes;
        String sha256;
        SecretScanner.ScanResult scan;
        try {
            compressedBytes = Files.size(logFile);
            sha256 = sha256Hex(logFile);
            scan = scanner.scanGzip(logFile);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the stored log of job " + jobId, e);
        }
        Map<String, Object> meta = baseMeta(repoId, runId, attempt, job, "STORED", "stored");
        meta.put("file", store.relative(logFile));
        meta.put("compressed_bytes", compressedBytes);
        meta.put("sha256", sha256);
        meta.put("quarantine", scan.quarantine());
        meta.put("needs_review", scan.needsReview());
        meta.put("scan_high", scan.highCount());
        meta.put("scan_medium", scan.mediumCount());
        meta.put("scan_kinds", scan.findings().stream().map(f -> f.kind().name()).distinct().sorted().toList());
        meta.put("scan_truncated", scan.findingsTruncated());
        store.writeIfAbsent(store.logMetaFile(repoId, jobId), Json.write(meta));

        if (result.status() == LogStatus.STORED) {
            s.logsStored++;
        } else {
            s.logsRecovered++;
        }
        if (scan.quarantine()) {
            s.logsQuarantined++;
            progress.accept("job " + jobId + ": secret-like content found, log quarantined (kept local only)");
        } else if (scan.needsReview()) {
            s.logsNeedReview++;
        }
    }

    private void recordMissingLog(
            long repoId, long runId, int attempt, Map<String, Object> job, LogDownloadResult result) {
        long jobId = Json.requirePositiveLong(job, "id", "job");
        Map<String, Object> meta = baseMeta(repoId, runId, attempt, job, result.status().name(), result.reason());
        store.writeIfAbsent(store.logMetaFile(repoId, jobId), Json.write(meta));
        progress.accept("job " + jobId + ": " + result.status() + " (" + result.reason() + ")");
    }

    private Map<String, Object> baseMeta(
            long repoId, long runId, int attempt, Map<String, Object> job, String status, String reason) {
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("schema_version", 1);
        meta.put("repo_id", repoId);
        meta.put("run_id", runId);
        meta.put("run_attempt", attempt);
        meta.put("job_id", Json.longOf(job.get("id"), -1));
        meta.put("job_name", Json.string(job.get("name"), ""));
        meta.put("job_conclusion", Json.string(job.get("conclusion"), ""));
        meta.put("status", status);
        meta.put("reason", reason);
        meta.put("fetched_at", clock.instant().toString());
        meta.put("api_version", apiVersion);
        return meta;
    }

    private static void recordRate(HarvestSummary s, GitHubResponse response) {
        response.rateLimit().ifPresent(limit -> s.lastRateLimit =
                limit.remaining() + "/" + limit.limit() + " remaining, resets " + limit.resetAt());
    }

    private static String sha256Hex(Path file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}