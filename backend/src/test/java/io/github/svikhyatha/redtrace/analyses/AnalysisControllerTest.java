package io.github.svikhyatha.redtrace.analyses;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AnalysisControllerTest {
    private final FakeAnalysisStore store = new FakeAnalysisStore();
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new AnalysisController(new AnalysisService(store), store)).build();

    private MvcResult postJson(String json) throws Exception {
        return mvc.perform(post("/analyses").contentType(MediaType.APPLICATION_JSON).content(json)).andReturn();
    }

    @Test
    void validLogReturns201WithTheStoredAnalysis() throws Exception {
        MvcResult res = postJson("{\"log\":\"##[group]Run x\\ncurl: (22) The requested URL returned error: 503\\n"
                + "##[error]Process completed with exit code 22.\"}");
        assertEquals(201, res.getResponse().getStatus());
        String body = res.getResponse().getContentAsString();
        assertTrue(body.contains("\"failureClass\":\"INFRA_NETWORK\""), body);
        assertTrue(body.contains("returned error: 503"), body);
        assertTrue(body.contains("\"id\":1"), body);
        assertTrue(body.contains("\"createdAt\":\"2026-12-20T10:00:00Z\""), body);
        assertEquals(1, store.saved.size());
    }

    @Test
    void blankLogIsRejectedWith400() throws Exception {
        assertEquals(400, postJson("{\"log\":\"   \"}").getResponse().getStatus());
        assertEquals(0, store.saved.size());
    }

    @Test
    void missingLogIsRejectedWith400() throws Exception {
        assertEquals(400, postJson("{}").getResponse().getStatus());
    }

    @Test
    void brokenJsonIsRejectedWith400() throws Exception {
        assertEquals(400, postJson("{not json").getResponse().getStatus());
    }

    @Test
    void onlyAGithubRunLinkIsAccepted() throws Exception {
        String run = "https://github.com/a/b/actions/runs/123";
        MvcResult ok = postJson("{\"log\":\"x\",\"runUrl\":\"" + run + "/job/9\"}");
        assertEquals(201, ok.getResponse().getStatus());
        assertTrue(ok.getResponse().getContentAsString().contains("\"runUrl\":\"" + run + "\""));
        for (String bad : new String[] {"", "javascript:alert(1)", "http://github.com/a/b/actions/runs/123",
                "https://github.com.evil.example/a/b/actions/runs/123", "https://github.com/a/b", run + "x",
                "see " + run}) {
            assertEquals(400, postJson("{\"log\":\"x\",\"runUrl\":\"" + bad + "\"}").getResponse().getStatus(), bad);
        }
        assertEquals(1, store.saved.size());
    }

    private MvcResult getUrl(String url) throws Exception {
        return mvc.perform(get(url)).andReturn();
    }

    @Test
    void listIsEmptyBeforeAnythingIsStored() throws Exception {
        MvcResult res = getUrl("/analyses");
        assertEquals(200, res.getResponse().getStatus());
        assertEquals("[]", res.getResponse().getContentAsString());
    }

    @Test
    void listShowsTheNewestFirst() throws Exception {
        postJson("{\"log\":\"first\"}");
        postJson("{\"log\":\"second\"}");
        String body = getUrl("/analyses").getResponse().getContentAsString();
        assertTrue(body.startsWith("[{\"id\":2,"), body);
        assertTrue(body.contains("{\"id\":1,"), body);
    }

    @Test
    void oneAnalysisIsTheSameAsThePostResponse() throws Exception {
        String created = postJson("{\"log\":\"hello\"}").getResponse().getContentAsString();
        MvcResult res = getUrl("/analyses/1");
        assertEquals(200, res.getResponse().getStatus());
        assertEquals(created, res.getResponse().getContentAsString());
    }

    @Test
    void unknownIdIs404() throws Exception {
        assertEquals(404, getUrl("/analyses/99").getResponse().getStatus());
    }

    @Test
    void idThatIsNotANumberIs400() throws Exception {
        assertEquals(400, getUrl("/analyses/abc").getResponse().getStatus());
    }
}
