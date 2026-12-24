package io.github.svikhyatha.redtrace.flaky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class FlakyControllerTest {
    private String askedFor = "unset";
    private final FlakyStore store = new FlakyStore() {
        @Override
        public FlakyReport report(String repo) {
            askedFor = repo;
            return new FlakyReport(
                    List.of(new FlakyTest("o/r", "a.A.t", 2, 1, Instant.EPOCH, "https://github.com/o/r/actions/runs/1")),
                    List.of(new ConsistentFailure("o/r", "a.B.t", 1, 3, Instant.EPOCH,
                            "https://github.com/o/r/actions/runs/2")));
        }

        @Override
        public List<FlakyTest> known(String repo, java.util.Collection<String> tests) {
            return List.of();
        }

        @Override
        public RunFlaky forJob(String repo, long runId, String workflowName, String jobName, int passedAttempt) {
            return new RunFlaky(false, java.util.Map.of());
        }
    };
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FlakyController(store)).build();

    @Test
    void returnsBothListsAndPassesTheRepository() throws Exception {
        String body = mvc.perform(get("/flaky").param("repo", "o/r")).andReturn().getResponse().getContentAsString();
        assertTrue(body.contains("\"failedThenPassed\":2"), body);
        assertTrue(body.contains("\"consistent\":[{"), body);
        assertTrue(body.contains("\"failedAttempts\":3"), body);
        assertEquals("o/r", askedFor);
        mvc.perform(get("/flaky"));
        assertEquals(null, askedFor);
    }

    @Test
    void aBadRepositoryGives400() throws Exception {
        assertEquals(400, mvc.perform(get("/flaky").param("repo", "../x")).andReturn().getResponse().getStatus());
    }
}
