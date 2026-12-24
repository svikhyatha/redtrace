package io.github.svikhyatha.redtrace.flaky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

/** Like ContractTest: GET /flaky must speak exactly the "flaky" JSON of frontend/src/contract.json (D-065, D-074). */
class FlakyContractTest {
    private static final JsonMapper JSON = new JsonMapper();

    private final FlakyStore store = new FlakyStore() {
        @Override
        public FlakyReport report(String repo) {
            return new FlakyReport(
                    List.of(new FlakyTest("some-org/some-repo", "org.example.CalcTest.adds", 2, 1,
                            Instant.parse("2026-12-24T10:00:00Z"),
                            "https://github.com/some-org/some-repo/actions/runs/123")),
                    List.of(new ConsistentFailure("some-org/some-repo", "org.example.CalcTest.subtracts", 1, 3,
                            Instant.parse("2026-12-24T11:00:00Z"),
                            "https://github.com/some-org/some-repo/actions/runs/124")));
        }

        @Override
        public List<FlakyTest> known(String repo, Collection<String> tests) {
            return List.of();
        }

        @Override
        public RunFlaky forJob(String repo, long runId, String workflowName, String jobName, int passedAttempt) {
            return new RunFlaky(false, Map.of());
        }
    };

    @Test
    void theFlakyReportHasTheAgreedFields() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new FlakyController(store)).build();
        var expected = JSON.readTree(Files.readString(Path.of("..", "frontend", "src", "contract.json"))).get("flaky");
        var actual = JSON.readTree(mvc.perform(get("/flaky")).andReturn().getResponse().getContentAsString());
        assertEquals(expected, actual);
    }
}
