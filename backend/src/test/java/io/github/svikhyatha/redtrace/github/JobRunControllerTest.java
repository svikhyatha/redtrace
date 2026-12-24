package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class JobRunControllerTest {
    private final FakeJobRunStore runs = new FakeJobRunStore();
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new JobRunController(runs)).build();

    @Test
    void listsRecordedJobsAndFiltersByRepository() throws Exception {
        runs.record(new FinishedJob(77, "octo-org/example", 1, 5, 1, "ci", "build", GitHubJobProcessorTest.SHA, true));
        runs.record(new FinishedJob(77, "octo-org/other", 2, 6, 1, "ci", "build", GitHubJobProcessorTest.SHA, false));
        String all = mvc.perform(get("/job-runs")).andReturn().getResponse().getContentAsString();
        assertTrue(all.contains("\"jobId\":1") && all.contains("\"jobId\":2"), all);
        String one = mvc.perform(get("/job-runs").param("repo", "octo-org/other")).andReturn().getResponse()
                .getContentAsString();
        assertTrue(one.contains("\"jobId\":2") && !one.contains("\"jobId\":1"), one);
        assertTrue(one.contains("\"failedTests\":[]"), one);
    }

    @Test
    void aBadRepositoryGives400() throws Exception {
        assertEquals(400, mvc.perform(get("/job-runs").param("repo", "a/b?c")).andReturn().getResponse().getStatus());
        assertEquals(400, mvc.perform(get("/job-runs").param("repo", "../x")).andReturn().getResponse().getStatus());
    }
}
