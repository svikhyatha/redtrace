package io.github.svikhyatha.redtrace.analyses;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The frontend tests build their fake backend from frontend/src/contract.json. This test checks that the
 * real controllers speak exactly that JSON, so a renamed, added or removed field fails here.
 */
class ContractTest {
    private static final JsonMapper JSON = new JsonMapper();

    private final FakeAnalysisStore store = new FakeAnalysisStore();
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(
            new AnalysisController(new AnalysisService(store), store), new GroupController(store)).build();

    private static JsonNode contract(String name) throws Exception {
        return JSON.readTree(Files.readString(Path.of("..", "frontend", "src", "contract.json"))).get(name);
    }

    private JsonNode getJson(String url) throws Exception {
        return JSON.readTree(mvc.perform(get(url)).andReturn().getResponse().getContentAsString());
    }

    @Test
    void theRequestIsAccepted() throws Exception {
        assertEquals(201, mvc.perform(post("/analyses").contentType(MediaType.APPLICATION_JSON)
                .content(contract("request").toString())).andReturn().getResponse().getStatus());
    }

    @Test
    void anAnalysisHasTheAgreedFields() throws Exception {
        store.saved.add(new AnalysisResponse(1, Instant.parse("2026-12-20T10:00:00Z"), "INFRA_NETWORK",
                List.of("CODE_REGRESSION"), List.of("curl: (22) The requested URL returned error: 503"), "abc", "Run x",
                "https://github.com/some-org/some-repo/actions/runs/123"));
        assertEquals(contract("analysis"), getJson("/analyses/1"));
        assertEquals(contract("analysis"), getJson("/analyses").get(0));
    }

    @Test
    void aGroupHasTheAgreedFields() throws Exception {
        store.groups = List.of(new GroupResponse("abc", 2, Instant.parse("2026-12-20T10:00:00Z"),
                Instant.parse("2026-12-20T11:00:00Z"), 7, "INFRA_NETWORK",
                List.of("curl: (22) The requested URL returned error: 503")));
        assertEquals(contract("group"), getJson("/groups").get(0));
    }
}
