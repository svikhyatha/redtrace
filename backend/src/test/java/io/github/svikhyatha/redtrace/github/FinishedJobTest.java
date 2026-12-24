package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class FinishedJobTest {
    private final JsonMapper json = new JsonMapper();

    private JsonNode event(Consumer<ObjectNode> change) {
        ObjectNode e = (ObjectNode) json.readTree(TestFiles.failedJobEvent());
        change.accept((ObjectNode) e.get("workflow_job"));
        return e;
    }

    @Test
    void aFailedJobIsReadWithAttemptAndNames() {
        FinishedJob j = FinishedJob.from(event(x -> x.put("run_attempt", 2))).orElseThrow();
        assertEquals(new FinishedJob(77, "octo-org/example", 9001, 5005, 2, "ci", "build",
                GitHubJobProcessorTest.SHA, true), j);
        assertEquals(GitHubJobProcessorTest.JOB, j.queued());
    }

    @Test
    void aPassedJobIsReadToo() {
        FinishedJob j = FinishedJob.from(event(x -> x.put("conclusion", "success"))).orElseThrow();
        assertFalse(j.failed());
    }

    @Test
    void otherConclusionsAreIgnored() {
        for (String c : new String[] {"cancelled", "skipped", "timed_out", "neutral"}) {
            assertTrue(FinishedJob.from(event(x -> x.put("conclusion", c))).isEmpty(), c);
        }
        assertTrue(FinishedJob.from(event(x -> x.remove("conclusion"))).isEmpty());
    }

    @Test
    void aMissingAttemptIsRefusedAndMissingNamesAreEmpty() {
        assertThrows(IllegalArgumentException.class, () -> FinishedJob.from(event(x -> x.remove("run_attempt"))));
        assertThrows(IllegalArgumentException.class, () -> FinishedJob.from(event(x -> x.put("run_attempt", 0))));
        FinishedJob j = FinishedJob.from(event(x -> {
            x.remove("workflow_name");
            x.put("name", "n".repeat(500));
        })).orElseThrow();
        assertEquals("", j.workflowName());
        assertEquals(FinishedJob.MAX_NAME, j.jobName().length());
    }

    @Test
    void aPassedJobWithABadRepositoryIsRefused() {
        JsonNode bad = event(x -> x.put("conclusion", "success"));
        ((ObjectNode) bad.get("repository")).put("full_name", "../example");
        assertThrows(IllegalArgumentException.class, () -> FinishedJob.from(bad));
    }
}
