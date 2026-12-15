package io.github.svikhyatha.redtrace.harvester;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HarvestSummaryTest {

    @Test
    void refusedLogDownloadsNameTheStatusAndWhatGitHubSaid() {
        HarvestSummary summary = new HarvestSummary();
        summary.logsBlocked = true;
        summary.logsBlockedStatus = 403;
        summary.logsBlockedDetail = "HTTP 403 from https://api.github.com/x/logs: Must have admin rights to Repository.";
        String report = summary.report();
        assertTrue(report.contains("refused with HTTP 403"));
        assertTrue(report.contains("Must have admin rights to Repository."));
        assertTrue(report.contains("not a rate limit"));
    }

    @Test
    void refusedLogDownloadsWithoutDetailSaySo() {
        HarvestSummary summary = new HarvestSummary();
        summary.logsBlocked = true;
        summary.logsBlockedStatus = 401;
        assertTrue(summary.report().contains("no detail from GitHub"));
    }

    @Test
    void noRefusalMeansNoRefusalLine() {
        assertFalse(new HarvestSummary().report().contains("refused"));
    }
}