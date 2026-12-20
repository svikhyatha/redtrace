package io.github.svikhyatha.redtrace.analyses;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class GroupControllerTest {
    @Test
    void groupsAreReturnedAsJson() throws Exception {
        FakeAnalysisStore store = new FakeAnalysisStore();
        store.groups = List.of(new GroupResponse("abc", 3, FakeAnalysisStore.TIME, FakeAnalysisStore.TIME, 7,
                "INFRA_NETWORK", List.of("line")));
        MockHttpServletResponse res = MockMvcBuilders.standaloneSetup(new GroupController(store)).build()
                .perform(get("/groups")).andReturn().getResponse();
        assertEquals(200, res.getStatus());
        assertEquals("[{\"fingerprint\":\"abc\",\"count\":3,\"firstSeen\":\"2026-12-20T10:00:00Z\","
                + "\"lastSeen\":\"2026-12-20T10:00:00Z\",\"latestId\":7,\"failureClass\":\"INFRA_NETWORK\","
                + "\"evidence\":[\"line\"]}]", res.getContentAsString());
    }
}
