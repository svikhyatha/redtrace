package io.github.svikhyatha.redtrace.harvester;

import java.util.Locale;

/** Counters for one harvest of one repository. The report contains no URLs, tokens or log text. */
final class HarvestSummary {

    String repoFullName = "unknown";
    long repoId;
    String license = "unknown";
    boolean privateRepo;
    boolean fork;
    boolean archived;

    long runsAvailable = -1;
    int runsListed;
    int runsProcessed;
    int runsNew;
    int runsAlreadyStored;
    int rerunsSeen;

    int jobsFetched;
    int jobsReused;
    int jobsTruncated;
    int jobsMissing;
    int failedJobs;

    int logsStored;
    int logsRecovered;
    int logsAlreadyDone;
    int logsExpired;
    int logsNotFound;
    int logsUnavailable;
    int logsTooLarge;
    int logsFailed;
    int logsSkippedBlocked;
    int logsQuarantined;
    int logsNeedReview;
    boolean logsBlocked;
    int logsBlockedStatus;
    String logsBlockedDetail = "";

    String stoppedEarly;
    boolean budgetStop;
    String lastRateLimit = "not recorded";
    int apiRequests;
    int blobRequests;

    /** 0 = finished, 3 = request budget reached, 4 = stopped by a rate limit. */
    int exitCode() {
        if (stoppedEarly == null) {
            return 0;
        }
        return budgetStop ? 3 : 4;
    }

    String report() {
        StringBuilder text = new StringBuilder();
        add(text, "Repository: %s (id %d), license %s, private=%s, fork=%s, archived=%s",
                repoFullName, repoId, license, privateRepo, fork, archived);
        add(text, "Failed runs: %d listed (%s available), %d processed: %d new, %d already stored; reruns seen: %d",
                runsListed, runsAvailable < 0 ? "unknown" : Long.toString(runsAvailable),
                runsProcessed, runsNew, runsAlreadyStored, rerunsSeen);
        if (runsListed == 0) {
            add(text, "No failed runs were returned (none within the retention window, or none at all).");
        }
        add(text, "Jobs: %d fetched, %d reused, %d lists truncated, %d runs without jobs; %d failed jobs seen",
                jobsFetched, jobsReused, jobsTruncated, jobsMissing, failedJobs);
        add(text, "Logs: %d stored, %d recovered, %d already done, %d expired, %d not found, %d unavailable, "
                + "%d too large, %d temporarily failed, %d skipped after a refusal",
                logsStored, logsRecovered, logsAlreadyDone, logsExpired, logsNotFound, logsUnavailable,
                logsTooLarge, logsFailed, logsSkippedBlocked);
        add(text, "Secret scan: %d quarantined, %d need review", logsQuarantined, logsNeedReview);
        if (logsBlocked) {
            add(text, "Log downloads were refused with HTTP %d (%s). This is not a rate limit if the quota line below still shows remaining requests."
                    , logsBlockedStatus, logsBlockedDetail.isEmpty() ? "no detail from GitHub" : logsBlockedDetail);
        }
        if (stoppedEarly != null) {
            add(text, "Stopped early: %s", stoppedEarly);
        }
        add(text, "Rate limit after the last recorded API call: %s", lastRateLimit);
        add(text, "Requests: API %d, log storage %d", apiRequests, blobRequests);
        return text.toString();
    }

    private static void add(StringBuilder text, String format, Object... args) {
        text.append(String.format(Locale.ROOT, format, args)).append('\n');
    }
}