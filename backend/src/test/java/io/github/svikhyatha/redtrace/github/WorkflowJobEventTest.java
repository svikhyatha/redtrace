package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class WorkflowJobEventTest {
    private final JsonMapper json = new JsonMapper();

    private JsonNode event(Consumer<ObjectNode> change) {
        ObjectNode e = (ObjectNode) json.readTree(TestFiles.failedJobEvent());
        change.accept(e);
        return e;
    }

    private ObjectNode job(ObjectNode e) {
        return (ObjectNode) e.get("workflow_job");
    }

    @Test
    void aFailedJobIsRead() {
        WorkflowJobEvent e = WorkflowJobEvent.failedJob(event(x -> { })).orElseThrow();
        assertEquals(new WorkflowJobEvent(77, "octo-org/example", 9001, 5005,
                "0123456789abcdef0123456789abcdef01234567"), e);
        assertEquals("https://github.com/octo-org/example/actions/runs/5005", e.runUrl());
    }

    @Test
    void otherActionsAndConclusionsAreIgnored() {
        assertTrue(WorkflowJobEvent.failedJob(event(x -> x.put("action", "in_progress"))).isEmpty());
        for (String c : new String[] {"success", "cancelled", "skipped", "timed_out"}) {
            assertTrue(WorkflowJobEvent.failedJob(event(x -> job(x).put("conclusion", c))).isEmpty(), c);
        }
        assertTrue(WorkflowJobEvent.failedJob(json.readTree("{\"zen\":\"Keep it simple.\"}")).isEmpty());
    }

    @Test
    void namesThatCouldChangeAnApiPathAreRefused() {
        for (String repo : new String[] {"octo-org/example/../x", "../example", "octo-org", "a/b?c", "a/b c", "a/.."}) {
            assertThrows(IllegalArgumentException.class, () -> WorkflowJobEvent.failedJob(
                    event(x -> ((ObjectNode) x.get("repository")).put("full_name", repo))), repo);
        }
        assertThrows(IllegalArgumentException.class,
                () -> WorkflowJobEvent.failedJob(event(x -> job(x).put("head_sha", "main"))));
    }

    @Test
    void missingOrBadIdsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> WorkflowJobEvent.failedJob(event(x -> x.remove("installation"))));
        assertThrows(IllegalArgumentException.class, () -> WorkflowJobEvent.failedJob(event(x -> job(x).put("id", "9001"))));
        assertThrows(IllegalArgumentException.class, () -> WorkflowJobEvent.failedJob(event(x -> job(x).put("run_id", -1))));
    }
}
