package io.github.svikhyatha.redtrace.analyses;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class GroupController {
    private final AnalysisStore store;

    public GroupController(AnalysisStore store) {
        this.store = store;
    }

    @GetMapping("/groups")
    public List<GroupResponse> list() {
        return store.findGroups();
    }
}
