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
 * Receives GitHub App webhooks. Order: switched off unless configured (404), size limit (413), signature (401),
 * then only failed workflow_job events do work (200); any other event gets 204.
 */
@RestController
class WebhookController {
    /** Largest body read. A workflow_job event is far smaller. */
    static final int MAX_BODY = 1024 * 1024;
    private static final Logger LOG = LoggerFactory.getLogger(WebhookController.class);

    private final GitHubAppProperties props;
    private final GitHubWebhookService service;
    private final JsonMapper json;

    WebhookController(GitHubAppProperties props, GitHubWebhookService service, JsonMapper json) {
        this.props = props;
        this.service = service;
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
        Optional<WorkflowJobEvent> job;
        try {
            job = WorkflowJobEvent.failedJob(json.readTree(body));
        } catch (JacksonException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
        if (job.isEmpty()) {
            return ResponseEntity.noContent().build();
        }
        try {
            GitHubWebhookService.Outcome outcome = service.handle(job.get());
            LOG.info("GitHub job {} of {}: {}", job.get().jobId(), job.get().repo(), outcome);
            return ResponseEntity.ok(outcome.name());
        } catch (GitHubException e) {
            LOG.warn("GitHub job {} of {}: {}", job.get().jobId(), job.get().repo(), e.getMessage());
            return ResponseEntity.status(502).build();
        }
    }
}
