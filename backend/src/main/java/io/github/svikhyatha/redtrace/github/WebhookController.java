package io.github.svikhyatha.redtrace.github;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Receives GitHub App webhooks. Order: switched off unless configured (404), size limit (413), signature (401).
 * Then every workflow_job that passed or failed is recorded in job_runs (D-074). A failed job is put in the queue
 * to be analyzed (202 QUEUED, or 200 ALREADY_QUEUED). A passed job gets 200 RECORDED (or ALREADY_RECORDED), unless an
 * earlier attempt of it failed: then it is queued for a flaky-test check (202 QUEUED). Any other event gets 204.
 * The answer comes at once: the work is done later by JobWorker, because GitHub waits only 10 seconds.
 */
@RestController
class WebhookController {
    /** Largest body read. A workflow_job event is far smaller. */
    static final int MAX_BODY = 1024 * 1024;
    private static final Logger LOG = LoggerFactory.getLogger(WebhookController.class);

    private final GitHubAppProperties props;
    private final JobQueue queue;
    private final JobRunStore runs;
    private final JobWorker worker;
    private final JsonMapper json;

    WebhookController(GitHubAppProperties props, JobQueue queue, JobRunStore runs, JobWorker worker,
                      JsonMapper json) {
        this.props = props;
        this.queue = queue;
        this.runs = runs;
        this.worker = worker;
        this.json = json;
    }

    @PostMapping("/github/webhook")
    ResponseEntity<String> receive(@RequestHeader(name = "X-GitHub-Event", required = false) String event,
                                   @RequestHeader(name = "X-Hub-Signature-256", required = false) String signature,
                                   HttpServletRequest request) throws IOException {
        if (!props.configured()) {
            return ResponseEntity.notFound().build();
        }
        byte[] body;
        try (InputStream in = request.getInputStream()) {
            body = in.readNBytes(MAX_BODY + 1);
        }
        if (body.length > MAX_BODY) {
            return ResponseEntity.status(413).build();
        }
        if (!WebhookSignature.valid(props.webhookSecret(), body, signature)) {
            return ResponseEntity.status(401).build();
        }
        if (!"workflow_job".equals(event)) {
            return ResponseEntity.noContent().build();
        }
        Optional<FinishedJob> finished;
        try {
            finished = FinishedJob.from(json.readTree(body));
        } catch (JacksonException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
        if (finished.isEmpty()) {
            return ResponseEntity.noContent().build();
        }
        FinishedJob job = finished.get();
        boolean recorded = runs.record(job);
        if (!job.failed() && !runs.hadFailedAttempt(job)) {
            return ResponseEntity.ok(recorded ? "RECORDED" : "ALREADY_RECORDED");
        }
        if (!queue.enqueue(job.queued())) {
            return ResponseEntity.ok("ALREADY_QUEUED");
        }
        worker.wakeUp();
        LOG.info("GitHub job {} of {}: queued", job.jobId(), job.repo());
        return ResponseEntity.status(202).body("QUEUED");
    }
}
