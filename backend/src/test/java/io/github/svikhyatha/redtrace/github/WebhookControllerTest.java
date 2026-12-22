package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import io.github.svikhyatha.redtrace.analyses.AnalysisService;
import io.github.svikhyatha.redtrace.analyses.FakeAnalysisStore;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

class WebhookControllerTest {
    private final FakeAnalysisStore store = new FakeAnalysisStore();
    private final FakeGitHub github = new FakeGitHub();

    private MockMvc mvc(GitHubAppProperties props) {
        GitHubWebhookService service = new GitHubWebhookService(github, new AnalysisService(store), store);
        return MockMvcBuilders.standaloneSetup(new WebhookController(props, service, new JsonMapper())).build();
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
    void aSignedFailedJobIsAnalyzedOnce() throws Exception {
        String body = TestFiles.failedJobEvent();
        MvcResult first = send(mvc, "workflow_job", body, TestFiles.sign(TestFiles.SECRET, body));
        assertEquals(200, first.getResponse().getStatus());
        assertEquals("ANALYZED", first.getResponse().getContentAsString());
        MvcResult again = send(mvc, "workflow_job", body, TestFiles.sign(TestFiles.SECRET, body));
        assertEquals("ALREADY_STORED", again.getResponse().getContentAsString());
        assertEquals(1, store.saved.size());
    }

    @Test
    void badOrMissingSignaturesAreRefusedBeforeAnyWork() throws Exception {
        String body = TestFiles.failedJobEvent();
        assertEquals(401, status("workflow_job", body, null));
        assertEquals(401, status("workflow_job", body, TestFiles.sign("wrong secret", body)));
        assertEquals(401, status("workflow_job", body + " ", TestFiles.sign(TestFiles.SECRET, body)));
        assertTrue(github.calls.isEmpty());
        assertTrue(store.saved.isEmpty());
    }

    @Test
    void otherEventsAndOtherConclusionsAreAcceptedAndIgnored() throws Exception {
        String ping = "{\"zen\":\"Keep it simple.\",\"hook_id\":1}";
        assertEquals(204, status("ping", ping, TestFiles.sign(TestFiles.SECRET, ping)));
        String ok = TestFiles.failedJobEvent().replace("\"conclusion\": \"failure\"", "\"conclusion\": \"success\"");
        assertEquals(204, status("workflow_job", ok, TestFiles.sign(TestFiles.SECRET, ok)));
        assertTrue(github.calls.isEmpty());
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
    void aGitHubFailureGives502AndStoresNothing() throws Exception {
        github.failOnLog = new GitHubException("job log: GitHub answered 404");
        String body = TestFiles.failedJobEvent();
        assertEquals(502, status("workflow_job", body, TestFiles.sign(TestFiles.SECRET, body)));
        assertTrue(store.saved.isEmpty());
    }

    @Test
    void withoutTheAppSettingsTheEndpointIsOff() throws Exception {
        MockMvc off = mvc(new GitHubAppProperties(null, null, null, null));
        String body = TestFiles.failedJobEvent();
        assertEquals(404, send(off, "workflow_job", body, TestFiles.sign("x", body)).getResponse().getStatus());
    }
}
