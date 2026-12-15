package io.github.svikhyatha.redtrace.harvester;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.githubclient.BudgetedRequester;
import io.github.svikhyatha.redtrace.githubclient.GitHubApiException;
import io.github.svikhyatha.redtrace.githubclient.GitHubClient;
import io.github.svikhyatha.redtrace.githubclient.GitHubClientConfig;
import io.github.svikhyatha.redtrace.githubclient.LogDownloader;
import io.github.svikhyatha.redtrace.githubclient.LogLocationPolicy;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RepoHarvesterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path temp;

    private final List<StubGitHub> stubs = new ArrayList<>();
    private final List<String> progress = new ArrayList<>();

    private record Rig(BudgetedRequester budget, ArtifactStore store, RepoHarvester harvester) {
    }

    @AfterEach
    void closeStubs() {
        stubs.forEach(StubGitHub::close);
    }

    private StubGitHub stub() {
        StubGitHub stub = new StubGitHub();
        stubs.add(stub);
        return stub;
    }

    private StubGitHub twoFailedRuns() {
        return stub()
                .repo("octo", "demo", 7)
                .runs("octo", "demo", StubGitHub.run(101, 1), StubGitHub.run(102, 1))
                .jobs("octo", "demo", 101, 1, 2, StubGitHub.job(501, "failure"), StubGitHub.job(502, "success"))
                .jobs("octo", "demo", 102, 1, 1, StubGitHub.job(503, "failure"))
                .log(501, "log of job 501\nBUILD FAILURE\n")
                .log(503, "log of job 503\nBUILD FAILURE\n");
    }

    private Rig rig(StubGitHub stub, Path dir, int maxRequests, Optional<String> token) {
        GitHubClient client = new GitHubClient(new GitHubClientConfig(
                stub.baseUrl(), GitHubClientConfig.DEFAULT_API_VERSION, "redtrace-test/0", () -> token,
                Duration.ofSeconds(5)));
        BudgetedRequester budget = new BudgetedRequester(client::get, maxRequests);
        LogDownloader downloader =
                new LogDownloader(budget, LogLocationPolicy.allowLoopbackForTests(), 1_000_000, 1, Duration.ofSeconds(5));
        ArtifactStore store = new ArtifactStore(dir);
        RepoHarvester harvester = new RepoHarvester(
                budget, downloader, new SecretScanner(), store, CLOCK, GitHubClientConfig.DEFAULT_API_VERSION, progress::add);
        return new Rig(budget, store, harvester);
    }

    private static Map<String, String> snapshot(Path root) throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = walk.filter(Files::isRegularFile).toList();
        }
        Map<String, String> result = new TreeMap<>();
        for (Path file : files) {
            result.put(root.relativize(file).toString().replace('\\', '/'),
                    Base64.getEncoder().encodeToString(Files.readAllBytes(file)));
        }
        return result;
    }

    private static String sha256Hex(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    private static byte[] gzip(String text) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (OutputStream out = new GZIPOutputStream(bytes)) {
            out.write(text.getBytes(UTF_8));
        }
        return bytes.toByteArray();
    }

    private static Map<String, Object> meta(ArtifactStore store, long jobId) {
        return Json.parseObject(store.read(store.logMetaFile(7, jobId)), "meta");
    }

    @Test
    void storesRepoRunsJobsAndLogsWithMetadata() throws Exception {
        StubGitHub stub = twoFailedRuns();
        Rig rig = rig(stub, temp, 100, Optional.empty());
        HarvestSummary summary = rig.harvester().harvest("octo", "demo", 10);
        ArtifactStore store = rig.store();

        assertNull(summary.stoppedEarly);
        assertTrue(Files.exists(store.repoFile(7)));
        assertTrue(Files.exists(store.runFile(7, 101, 1)));
        assertTrue(Files.exists(store.runFile(7, 102, 1)));
        assertTrue(Files.exists(store.jobsFile(7, 101, 1)));
        assertTrue(Files.exists(store.jobsFile(7, 102, 1)));
        assertTrue(Files.exists(store.logFile(7, 501)));
        assertTrue(Files.exists(store.logFile(7, 503)));
        assertFalse(Files.exists(store.logFile(7, 502)));
        assertEquals(2, summary.runsNew);
        assertEquals(2, summary.failedJobs);
        assertEquals(2, summary.logsStored);
        assertEquals("Apache-2.0", summary.license);
        assertEquals(6, stub.apiCount());
        assertEquals(2, stub.blobCount());

        Map<String, Object> meta = meta(store, 501);
        assertEquals("STORED", meta.get("status"));
        assertEquals(false, meta.get("quarantine"));
        assertEquals(sha256Hex(Files.readAllBytes(store.logFile(7, 501))), meta.get("sha256"));
        assertEquals("raw/7/logs/501.log.gz", meta.get("file"));
        assertEquals("2026-12-15T10:00:00Z", meta.get("fetched_at"));
        assertEquals(101L, ((Number) meta.get("run_id")).longValue());
    }

    @Test
    void secondRunMakesOnlyTheListingRequestsAndChangesNothing() throws Exception {
        StubGitHub stub = twoFailedRuns();
        rig(stub, temp, 100, Optional.empty()).harvester().harvest("octo", "demo", 10);
        Map<String, String> before = snapshot(temp);
        long apiBefore = stub.apiCount();
        long blobBefore = stub.blobCount();

        HarvestSummary again = rig(stub, temp, 100, Optional.empty()).harvester().harvest("octo", "demo", 10);

        assertEquals(2, stub.apiCount() - apiBefore);
        assertEquals(0, stub.blobCount() - blobBefore);
        assertEquals(before, snapshot(temp));
        assertEquals(0, again.runsNew);
        assertEquals(2, again.runsAlreadyStored);
        assertEquals(2, again.logsAlreadyDone);
    }

    @Test
    void interruptedRunResumesToTheSameResultAsAnUninterruptedRun() throws Exception {
        Path full = temp.resolve("full");
        Path resumed = temp.resolve("resumed");
        StubGitHub stub = twoFailedRuns();

        assertNull(rig(stub, full, 100, Optional.empty()).harvester().harvest("octo", "demo", 10).stoppedEarly);

        HarvestSummary partial = rig(stub, resumed, 4, Optional.empty()).harvester().harvest("octo", "demo", 10);
        assertNotNull(partial.stoppedEarly);
        assertTrue(partial.budgetStop);
        assertEquals(3, partial.exitCode());
        assertNotEquals(snapshot(full), snapshot(resumed));

        HarvestSummary finished = rig(stub, resumed, 100, Optional.empty()).harvester().harvest("octo", "demo", 10);
        assertNull(finished.stoppedEarly);
        assertEquals(snapshot(full), snapshot(resumed));
    }

    @Test
    void quarantinesALogWithASecretWithoutCopyingTheSecretIntoMetadata() throws Exception {
        String token = "ghp" + "_" + "aB3".repeat(12);
        StubGitHub stub = stub()
                .repo("octo", "demo", 7)
                .runs("octo", "demo", StubGitHub.run(101, 1))
                .jobs("octo", "demo", 101, 1, 1, StubGitHub.job(501, "failure"))
                .log(501, "build output\nleaked " + token + "\ndone\n");
        Rig rig = rig(stub, temp, 100, Optional.empty());
        HarvestSummary summary = rig.harvester().harvest("octo", "demo", 10);

        Map<String, Object> meta = meta(rig.store(), 501);
        assertEquals(true, meta.get("quarantine"));
        assertEquals(List.of("GITHUB_TOKEN"), meta.get("scan_kinds"));
        assertEquals(1, ((Number) meta.get("scan_high")).intValue());
        assertEquals(1, summary.logsQuarantined);
        assertFalse(summary.report().contains(token));
        assertTrue(progress.stream().noneMatch(line -> line.contains(token)));
        try (Stream<Path> walk = Files.walk(temp)) {
            for (Path file : walk.filter(Files::isRegularFile).filter(p -> !p.toString().endsWith(".gz")).toList()) {
                assertFalse(Files.readString(file).contains(token), "secret found in " + file.getFileName());
            }
        }
    }

    @Test
    void expiredLogIsRecordedAndNotRequestedAgain() {
        StubGitHub stub = stub()
                .repo("octo", "demo", 7)
                .runs("octo", "demo", StubGitHub.run(101, 1))
                .jobs("octo", "demo", 101, 1, 1, StubGitHub.job(501, "failure"))
                .logApiStatus(501, 410);
        Rig rig = rig(stub, temp, 100, Optional.empty());
        HarvestSummary summary = rig.harvester().harvest("octo", "demo", 10);

        assertEquals(1, summary.logsExpired);
        assertEquals("EXPIRED", meta(rig.store(), 501).get("status"));
        assertFalse(Files.exists(rig.store().logFile(7, 501)));

        long logRequests = stub.requests().stream().filter(r -> r.endsWith("/logs")).count();
        rig(stub, temp, 100, Optional.empty()).harvester().harvest("octo", "demo", 10);
        assertEquals(logRequests, stub.requests().stream().filter(r -> r.endsWith("/logs")).count());
    }

    @Test
    void refusedLogDownloadsStopFurtherLogRequestsButMetadataContinues() {
        StubGitHub stub = stub()
                .repo("octo", "demo", 7)
                .runs("octo", "demo", StubGitHub.run(101, 1), StubGitHub.run(102, 1))
                .jobs("octo", "demo", 101, 1, 2, StubGitHub.job(501, "failure"), StubGitHub.job(502, "failure"))
                .jobs("octo", "demo", 102, 1, 1, StubGitHub.job(503, "failure"))
                .logApiStatus(501, 403)
                .logApiStatus(502, 403)
                .logApiStatus(503, 403);
        Rig rig = rig(stub, temp, 100, Optional.empty());
        HarvestSummary summary = rig.harvester().harvest("octo", "demo", 10);

        assertTrue(summary.logsBlocked);
        assertEquals(403, summary.logsBlockedStatus);
        assertEquals(2, summary.logsSkippedBlocked);
        assertEquals(1, stub.requests().stream().filter(r -> r.endsWith("/logs")).count());
        assertEquals(5, stub.apiCount());
        assertTrue(Files.exists(rig.store().jobsFile(7, 101, 1)));
        assertTrue(Files.exists(rig.store().jobsFile(7, 102, 1)));
        assertFalse(Files.exists(rig.store().logMetaFile(7, 501)));
        assertTrue(summary.report().contains("refused with HTTP 403"));
    }

    @Test
    void aStoredLogWithoutMetadataIsRecoveredWithoutAnyRequest() throws Exception {
        StubGitHub stub = twoFailedRuns();
        ArtifactStore store = new ArtifactStore(temp);
        Files.createDirectories(store.logFile(7, 501).getParent());
        Files.write(store.logFile(7, 501), gzip("log saved before a crash\n"));

        HarvestSummary summary = rig(stub, temp, 100, Optional.empty()).harvester().harvest("octo", "demo", 10);

        assertEquals(1, summary.logsRecovered);
        assertEquals(1, summary.logsStored);
        Map<String, Object> meta = meta(store, 501);
        assertEquals("STORED", meta.get("status"));
        assertEquals(sha256Hex(Files.readAllBytes(store.logFile(7, 501))), meta.get("sha256"));
        assertTrue(stub.requests().stream().noneMatch(r -> r.contains("/jobs/501/logs")));
    }

    @Test
    void leftoverPartFilesDoNotBreakARun() throws Exception {
        StubGitHub stub = twoFailedRuns();
        ArtifactStore store = new ArtifactStore(temp);
        Files.createDirectories(store.runFile(7, 101, 1).getParent());
        Files.createDirectories(store.logFile(7, 501).getParent());
        Files.writeString(Path.of(store.runFile(7, 101, 1) + ".part"), "junk");
        Files.writeString(Path.of(store.logFile(7, 501) + ".part"), "junk");

        HarvestSummary summary = rig(stub, temp, 100, Optional.empty()).harvester().harvest("octo", "demo", 10);

        assertNull(summary.stoppedEarly);
        assertEquals(2, summary.logsStored);
        try (Stream<Path> walk = Files.walk(temp)) {
            assertTrue(walk.noneMatch(p -> p.toString().endsWith(".part")));
        }
        assertEquals(101L, ((Number) Json.parseObject(store.read(store.runFile(7, 101, 1)), "run").get("id")).longValue());
    }

    @Test
    void maxRunsLimitsTheNumberOfProcessedRuns() {
        StubGitHub stub = stub()
                .repo("octo", "demo", 7)
                .runs("octo", "demo",
                        StubGitHub.run(101, 1), StubGitHub.run(102, 1), StubGitHub.run(103, 1),
                        StubGitHub.run(104, 1), StubGitHub.run(105, 1))
                .jobs("octo", "demo", 101, 1, 0)
                .jobs("octo", "demo", 102, 1, 0);
        Rig rig = rig(stub, temp, 100, Optional.empty());
        HarvestSummary summary = rig.harvester().harvest("octo", "demo", 2);

        assertEquals(5, summary.runsListed);
        assertEquals(2, summary.runsProcessed);
        assertTrue(Files.exists(rig.store().runFile(7, 102, 1)));
        assertFalse(Files.exists(rig.store().runFile(7, 103, 1)));
    }

    @Test
    void unexpectedResponseShapeFailsWithoutStoringRuns() {
        StubGitHub stub = stub().repo("octo", "demo", 7).runsBody("octo", "demo", "{\"nope\":1}");
        Rig rig = rig(stub, temp, 100, Optional.empty());
        assertThrows(IllegalStateException.class, () -> rig.harvester().harvest("octo", "demo", 10));
        assertTrue(Files.exists(rig.store().repoFile(7)));
        assertFalse(Files.exists(temp.resolve("raw").resolve("7").resolve("runs")));
    }

    @Test
    void unknownRepositoryPropagatesNotFoundAndWritesNothing() {
        StubGitHub stub = stub();
        Rig rig = rig(stub, temp, 100, Optional.empty());
        assertThrows(GitHubApiException.NotFound.class, () -> rig.harvester().harvest("octo", "missing", 10));
        assertFalse(Files.exists(temp.resolve("raw")));
    }

    @Test
    void truncatedJobListsAreCounted() {
        StubGitHub stub = stub()
                .repo("octo", "demo", 7)
                .runs("octo", "demo", StubGitHub.run(101, 1))
                .jobs("octo", "demo", 101, 1, 150, StubGitHub.job(501, "success"));
        HarvestSummary summary = rig(stub, temp, 100, Optional.empty()).harvester().harvest("octo", "demo", 10);
        assertEquals(1, summary.jobsTruncated);
    }

    @Test
    void rerunsUseTheAttemptInFileNamesAndRequests() {
        StubGitHub stub = stub()
                .repo("octo", "demo", 7)
                .runs("octo", "demo", StubGitHub.run(101, 2))
                .jobs("octo", "demo", 101, 2, 1, StubGitHub.job(501, "success"));
        Rig rig = rig(stub, temp, 100, Optional.empty());
        HarvestSummary summary = rig.harvester().harvest("octo", "demo", 10);

        assertEquals(1, summary.rerunsSeen);
        assertTrue(Files.exists(rig.store().runFile(7, 101, 2)));
        assertTrue(Files.exists(rig.store().jobsFile(7, 101, 2)));
        assertTrue(stub.requests().contains("/repos/octo/demo/actions/runs/101/attempts/2/jobs?per_page=100"));
    }

    @Test
    void noTokenOrSignedUrlIsWrittenAnywhereAndStorageGetsNoCredentials() throws Exception {
        String token = "test-secret-" + UUID.randomUUID();
        StubGitHub stub = twoFailedRuns();
        Rig rig = rig(stub, temp, 100, Optional.of(token));
        HarvestSummary summary = rig.harvester().harvest("octo", "demo", 10);

        assertEquals(2, summary.logsStored);
        assertTrue(stub.authorizationsOfApiRequests().stream().allMatch(value -> ("Bearer " + token).equals(value)));
        assertTrue(stub.authorizationsOfBlobRequests().stream().allMatch(value -> value == null));
        try (Stream<Path> walk = Files.walk(temp)) {
            for (Path file : walk.filter(Files::isRegularFile).filter(p -> !p.toString().endsWith(".gz")).toList()) {
                String text = Files.readString(file);
                assertFalse(text.contains(token), "token found in " + file.getFileName());
                assertFalse(text.contains(StubGitHub.SIGNATURE), "signed URL found in " + file.getFileName());
            }
        }
        assertFalse(summary.report().contains(token));
        assertFalse(summary.report().contains(StubGitHub.SIGNATURE));
        assertTrue(progress.stream().noneMatch(line -> line.contains(token) || line.contains(StubGitHub.SIGNATURE)));
    }
}