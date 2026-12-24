package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

class WebhookControllerTest {
    private final FakeJobQueue queue = new FakeJobQueue();
    private final FakeJobRunStore runs = new FakeJobRunStore();

    private MockMvc mvc(GitHubAppProperties props) {
        JobWorker worker = new JobWorker(props, queue, null, new GitHubAppClientTest.MovableClock());
        return MockMvcBuilders.standaloneSetup(new WebhookController(props, queue, runs, worker, new JsonMapper())).build();
    }

    private final MockMvc mvc = mvc(new GitHubAppProperties("123", "key", TestFiles.SECRET, null));

    private MvcResult send(MockMvc m, String event, String body, String signature) throws Exception {
        var req = post("/github/webhook").contentType(MediaType.APPLICATION_JSON).content(body);
        if (event != null) {
            req.header("X-GitHub-Event", event);
        }
        if (signature != null) {
            req.header("X-Hub-Signature-256", signature);
        }
        return m.perform(req).andReturn();
    }

    private int status(String event, String body, String signature) throws Exception {
        return send(mvc, event, body, signature).getResponse().getStatus();
    }

    @Test
    void aSignedFailedJobIsQueuedOnce() throws Exception {
        String body = TestFiles.failedJobEvent();
        MvcResult first = send(mvc, "workflow_job", body, TestFiles.sign(TestFiles.SECRET, body));
        assertEquals(202, first.getResponse().getStatus());
        assertEquals("QUEUED", first.getResponse().getContentAsString());
        MvcResult again = send(mvc, "workflow_job", body, TestFiles.sign(TestFiles.SECRET, body));
        assertEquals(200, again.getResponse().getStatus());
        assertEquals("ALREADY_QUEUED", again.getResponse().getContentAsString());
        assertEquals(1, queue.events.size());
        assertEquals(GitHubJobProcessorTest.JOB, queue.events.get(9001L));
        assertEquals(1, runs.jobs.size());
        assertTrue(runs.jobs.get(9001L).failed());
    }

    @Test
    void aSignedPassedJobIsRecordedOnceAndNotQueued() throws Exception {
        String body = TestFiles.failedJobEvent().replace("\"conclusion\": \"failure\"", "\"conclusion\": \"success\"")
                .replace("\"run_attempt\": 1", "\"run_attempt\": 2");
        MvcResult first = send(mvc, "workflow_job", body, TestFiles.sign(TestFiles.SECRET, body));
        assertEquals(200, first.getResponse().getStatus());
        assertEquals("RECORDED", first.getResponse().getContentAsString());
        MvcResult again = send(mvc, "workflow_job", body, TestFiles.sign(TestFiles.SECRET, body));
        assertEquals("ALREADY_RECORDED", again.getResponse().getContentAsString());
        assertTrue(queue.events.isEmpty());
        assertEquals(2, runs.jobs.get(9001L).runAttempt());
        assertEquals(java.util.List.of(), runs.tests.get(9001L));
    }

    @Test
    void aPassAfterAFailedAttemptIsQueuedForAFlakyCheck() throws Exception {
        String failed = TestFiles.failedJobEvent();
        send(mvc, "workflow_job", failed, TestFiles.sign(TestFiles.SECRET, failed));
        String passed = failed.replace("\"conclusion\": \"failure\"", "\"conclusion\": \"success\"")
                .replace("\"run_attempt\": 1", "\"run_attempt\": 2").replace("\"id\": 9001", "\"id\": 9100");
        MvcResult r = send(mvc, "workflow_job", passed, TestFiles.sign(TestFiles.SECRET, passed));
        assertEquals(202, r.getResponse().getStatus());
        assertEquals(WorkflowJobEvent.FLAKY, queue.events.get(9100L).kind());
        assertEquals(WorkflowJobEvent.ANALYZE, queue.events.get(9001L).kind());
    }

    @Test
    void badOrMissingSignaturesAreRefusedBeforeAnyWork() throws Exception {
        String body = TestFiles.failedJobEvent();
        assertEquals(401, status("workflow_job", body, null));
        assertEquals(401, status("workflow_job", body, TestFiles.sign("wrong secret", body)));
        assertEquals(401, status("workflow_job", body + " ", TestFiles.sign(TestFiles.SECRET, body)));
        assertTrue(queue.events.isEmpty());
        assertTrue(runs.jobs.isEmpty());
    }

    @Test
    void otherEventsAndOtherConclusionsAreAcceptedAndIgnored() throws Exception {
        String ping = "{\"zen\":\"Keep it simple.\",\"hook_id\":1}";
        assertEquals(204, status("ping", ping, TestFiles.sign(TestFiles.SECRET, ping)));
        String cancelled = TestFiles.failedJobEvent().replace("\"conclusion\": \"failure\"", "\"conclusion\": \"cancelled\"");
        assertEquals(204, status("workflow_job", cancelled, TestFiles.sign(TestFiles.SECRET, cancelled)));
        assertTrue(queue.events.isEmpty());
        assertTrue(runs.jobs.isEmpty());
    }

    @Test
    void brokenJsonAndBadFieldsGive400() throws Exception {
        String broken = "{not json";
        assertEquals(400, status("workflow_job", broken, TestFiles.sign(TestFiles.SECRET, broken)));
        String bad = TestFiles.failedJobEvent().replace("octo-org/example", "../example");
        assertEquals(400, status("workflow_job", bad, TestFiles.sign(TestFiles.SECRET, bad)));
    }

    @Test
    void aTooLargeBodyGives413() throws Exception {
        String big = "{\"x\":\"" + "a".repeat(WebhookController.MAX_BODY) + "\"}";
        assertEquals(413, status("workflow_job", big, TestFiles.sign(TestFiles.SECRET, big)));
    }

    @Test
    void withoutTheAppSettingsTheEndpointIsOff() throws Exception {
        MockMvc off = mvc(new GitHubAppProperties(null, null, null, null));
        String body = TestFiles.failedJobEvent();
        assertEquals(404, send(off, "workflow_job", body, TestFiles.sign("x", body)).getResponse().getStatus());
    }
}
