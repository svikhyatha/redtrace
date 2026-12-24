package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs the queue SQL against PostgreSQL, like JdbcAnalysisStoreTest. Rows are rolled back. Jobs that are already
 * in the table are pushed out of reach first (also rolled back), so only this test's job can be claimed.
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "REDTRACE_DB_TEST", matches = "true")
class JdbcJobQueueTest {
    @Autowired
    private JobQueue queue;
    @Autowired
    private JdbcClient jdbc;
    private WorkflowJobEvent job;

    @BeforeEach
    void setUp() {
        jdbc.sql("UPDATE github_jobs SET next_attempt_at = now() + interval '1 day', locked_until = now() + interval '1 day'")
                .update();
        long id = Math.abs(UUID.randomUUID().getMostSignificantBits() % 1_000_000_000_000L) + 1;
        job = new WorkflowJobEvent(77, "octo-org/example", id, 5005, "0123456789abcdef0123456789abcdef01234567");
    }

    private String column(String name) {
        return jdbc.sql("SELECT " + name + "::text FROM github_jobs WHERE job_id = ?").param(job.jobId())
                .query(String.class).single();
    }

    @Test
    void aJobIsQueuedOnceAndClaimedWithItsFields() {
        assertTrue(queue.enqueue(job));
        assertFalse(queue.enqueue(job));
        QueuedJob claimed = queue.claim().orElseThrow();
        assertEquals(job, claimed.event());
        assertEquals(1, claimed.attempts());
        assertEquals("running", column("status"));
        assertTrue(queue.claim().isEmpty(), "a running job is reserved");
    }

    @Test
    void retryDoneAndFailMoveTheJob() {
        queue.enqueue(job);
        long id = queue.claim().orElseThrow().id();
        queue.retryLater(id, Duration.ofMinutes(10), "job log: GitHub answered 503");
        assertEquals("queued", column("status"));
        assertEquals("job log: GitHub answered 503", column("last_error"));
        assertTrue(queue.claim().isEmpty(), "not due for 10 minutes");

        queue.retryLater(id, Duration.ZERO, "again");
        assertEquals(2, queue.claim().orElseThrow().attempts());
        queue.done(id);
        assertEquals("done", column("status"));
        assertEquals("true", column("(last_error IS NULL)"));
        assertTrue(queue.claim().isEmpty());

        queue.fail(id, "x".repeat(2000));
        assertEquals("failed", column("status"));
        assertEquals(500, column("last_error").length());
    }

    @Test
    void nextDueIsTheEarliestRetryOrReservationEnd() {
        jdbc.sql("UPDATE github_jobs SET status = 'done' WHERE status IN ('queued', 'running')").update();
        assertTrue(queue.nextDue().isEmpty());
        queue.enqueue(job);
        long id = queue.claim().orElseThrow().id();
        java.time.Instant reserved = queue.nextDue().orElseThrow();
        queue.retryLater(id, Duration.ofSeconds(30), "x");
        assertTrue(queue.nextDue().orElseThrow().isBefore(reserved));
        queue.done(id);
        assertTrue(queue.nextDue().isEmpty());
    }

    @Test
    void aRunningJobWhoseReservationRanOutIsClaimedAgain() {
        queue.enqueue(job);
        queue.claim().orElseThrow();
        jdbc.sql("UPDATE github_jobs SET locked_until = now() - interval '1 second' WHERE job_id = ?")
                .param(job.jobId()).update();
        assertEquals(2, queue.claim().orElseThrow().attempts());
    }

    @Test
    void theKindOfAJobIsKept() {
        WorkflowJobEvent flaky = new WorkflowJobEvent(77, job.repo(), job.jobId(), job.runId(), job.headSha(),
                WorkflowJobEvent.FLAKY);
        assertTrue(queue.enqueue(flaky));
        assertEquals(flaky, queue.claim().orElseThrow().event());
    }
}
