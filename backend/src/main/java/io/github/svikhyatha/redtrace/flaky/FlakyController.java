package io.github.svikhyatha.redtrace.flaky;

import java.util.regex.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** GET /flaky: flaky tests and consistent failures (D-074). Read-only. */
@RestController
class FlakyController {
    private static final Pattern REPO = Pattern.compile("[\\w.-]+/[\\w.-]+");
    private final FlakyStore store;

    FlakyController(FlakyStore store) {
        this.store = store;
    }

    @GetMapping("/flaky")
    ResponseEntity<FlakyReport> report(@RequestParam(required = false) String repo) {
        if (repo != null && (!REPO.matcher(repo).matches() || repo.contains(".."))) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(store.report(repo));
    }
}
