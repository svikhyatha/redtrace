package io.github.svikhyatha.redtrace.analyses;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AnalysisControllerTest {
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new AnalysisController(new AnalysisService())).build();

    private MvcResult postJson(String json) throws Exception {
        return mvc.perform(post("/analyses").contentType(MediaType.APPLICATION_JSON).content(json)).andReturn();
    }

    @Test
    void validLogReturns200WithTheAnalysis() throws Exception {
        MvcResult res = postJson("{\"log\":\"##[group]Run x\\ncurl: (22) The requested URL returned error: 503\\n"
                + "##[error]Process completed with exit code 22.\"}");
        assertEquals(200, res.getResponse().getStatus());
        String body = res.getResponse().getContentAsString();
        assertTrue(body.contains("\"failureClass\":\"INFRA_NETWORK\""), body);
        assertTrue(body.contains("returned error: 503"), body);
    }

    @Test
    void blankLogIsRejectedWith400() throws Exception {
        assertEquals(400, postJson("{\"log\":\"   \"}").getResponse().getStatus());
    }

    @Test
    void missingLogIsRejectedWith400() throws Exception {
        assertEquals(400, postJson("{}").getResponse().getStatus());
    }

    @Test
    void brokenJsonIsRejectedWith400() throws Exception {
        assertEquals(400, postJson("{not json").getResponse().getStatus());
    }
}
