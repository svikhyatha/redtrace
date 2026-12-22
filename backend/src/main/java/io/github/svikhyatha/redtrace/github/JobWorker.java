package io.github.svikhyatha.redtrace.github;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Processes due jobs one at a time. A failed try is repeated after 30 seconds, then 1, 2 and 4 minutes; after 5
 * tries the job is marked failed. The database is asked only when a webhook has just queued a job, when the next
 * job is due, or every 15 minutes, so a hosted database that sleeps when idle can sleep (D-072).
 */
class JobWorker {
    static final int MAX_ATTEMPTS = 5;
    static final Duration FIRST_DELAY = Duration.ofSeconds(30);
    static final Duration IDLE_CHECK = Duration.ofMinutes(15);
    private static final Logger LOG = LoggerFactory.getLogger(JobWorker.class);

    private final GitHubAppProperties props;
    private final JobQueue queue;
    private final GitHubJobProcessor processor;
    private final Clock clock;
    private volatile boolean woken = true;
    private volatile Instant nextCheck = Instant.EPOCH;

    JobWorker(GitHubAppProperties props, JobQueue queue, GitHubJobProcessor processor, Clock clock) {
        this.props = props;
        this.queue = queue;
        this.processor = processor;
        this.clock = clock;
    }

    /** Called after a webhook queued a job, so it is processed at the next poll. */
    void wakeUp() {
        woken = true;
    }

    /** Without the App settings there can be no jobs, and the database is not asked. */
    @Scheduled(fixedDelayString = "${redtrace.github.poll-ms:2000}", initialDelayString = "${redtrace.github.poll-ms:2000}")
    void poll() {
        if (!props.configured() || (!woken && clock.instant().isBefore(nextCheck))) {
            return;
        }
        // Cleared before the queue is read: a wake-up that arrives meanwhile stays set for the next poll.
        woken = false;
        while (true) {
            var job = queue.claim();
            if (job.isEmpty()) {
                break;
            }
            runOne(job.get());
        }
        Instant idle = clock.instant().plus(IDLE_CHECK);
        nextCheck = queue.nextDue().filter(t -> t.isBefore(idle)).orElse(idle);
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
