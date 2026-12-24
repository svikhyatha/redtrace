package io.github.svikhyatha.redtrace.github;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** GET /job-runs: the newest recorded jobs, used to check that no webhook was missed (D-074). Read-only. */
@RestController
class JobRunController {
    private static final Pattern REPO = Pattern.compile("[\\w.-]+/[\\w.-]+");
    private final JobRunStore runs;

    JobRunController(JobRunStore runs) {
        this.runs = runs;
    }

    @GetMapping("/job-runs")
    ResponseEntity<List<JobRun>> recent(@RequestParam(required = false) String repo) {
        if (repo != null && (!REPO.matcher(repo).matches() || repo.contains(".."))) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(runs.recent(repo));
    }
}
