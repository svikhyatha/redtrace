package io.github.svikhyatha.redtrace.github;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Takes due jobs from the queue every few seconds and processes them one at a time. A failed try is repeated
 * after 30 seconds, then 1, 2 and 4 minutes; after 5 tries the job is marked failed.
 */
@Component
class JobWorker {
    static final int MAX_ATTEMPTS = 5;
    static final Duration FIRST_DELAY = Duration.ofSeconds(30);
    private static final Logger LOG = LoggerFactory.getLogger(JobWorker.class);

    private final GitHubAppProperties props;
    private final JobQueue queue;
    private final GitHubJobProcessor processor;

    JobWorker(GitHubAppProperties props, JobQueue queue, GitHubJobProcessor processor) {
        this.props = props;
        this.queue = queue;
        this.processor = processor;
    }

    /** Without the App settings there can be no jobs, and the database is not asked. */
    @Scheduled(fixedDelayString = "${redtrace.github.poll-ms:2000}", initialDelayString = "${redtrace.github.poll-ms:2000}")
    void poll() {
        if (!props.configured()) {
            return;
        }
        while (true) {
            var job = queue.claim();
            if (job.isEmpty()) {
                return;
            }
            runOne(job.get());
        }
    }

    void runOne(QueuedJob job) {
        WorkflowJobEvent e = job.event();
        if (job.attempts() > MAX_ATTEMPTS) {
            queue.fail(job.id(), "gave up: the last try did not finish");
            LOG.warn("GitHub job {} of {}: failed, the last try did not finish", e.jobId(), e.repo());
            return;
        }
        try {
            processor.process(e);
            queue.done(job.id());
            LOG.info("GitHub job {} of {}: analyzed on try {}", e.jobId(), e.repo(), job.attempts());
        } catch (RuntimeException ex) {
            // GitHub errors carry a safe message. Others show only their type: their message could hold log text.
            String error = ex instanceof GitHubException ? ex.getMessage() : ex.getClass().getSimpleName();
            if (job.attempts() >= MAX_ATTEMPTS) {
                queue.fail(job.id(), error);
                LOG.warn("GitHub job {} of {}: failed after {} tries: {}", e.jobId(), e.repo(), job.attempts(), error);
            } else {
                Duration delay = delay(job.attempts());
                queue.retryLater(job.id(), delay, error);
                LOG.info("GitHub job {} of {}: try {} failed ({}), next in {} s", e.jobId(), e.repo(), job.attempts(),
                        error, delay.toSeconds());
            }
        }
    }

    /** 30 s after the first try, then doubling. */
    static Duration delay(int attempts) {
        return FIRST_DELAY.multipliedBy(1L << (attempts - 1));
    }
}
