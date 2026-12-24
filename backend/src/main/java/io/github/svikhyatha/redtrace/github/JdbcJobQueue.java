package io.github.svikhyatha.redtrace.github;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The job queue in the PostgreSQL table github_jobs (V4__create_github_jobs.sql). */
@Repository
class JdbcJobQueue implements JobQueue {
    /** How long a taken job stays reserved. Far longer than one try (three calls of at most 30 seconds). */
    static final Duration LOCK = Duration.ofMinutes(5);
    private static final int MAX_ERROR = 500;

    private final JdbcClient jdbc;

    JdbcJobQueue(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean enqueue(WorkflowJobEvent e) {
        return jdbc.sql("""
                        INSERT INTO github_jobs (job_id, installation_id, repo, run_id, head_sha, kind)
                        VALUES (?, ?, ?, ?, ?, ?)
                        ON CONFLICT (job_id) DO NOTHING
                        """)
                .params(e.jobId(), e.installationId(), e.repo(), e.runId(), e.headSha(), e.kind())
                .update() == 1;
    }

    @Override
    public Optional<QueuedJob> claim() {
        return jdbc.sql("""
                        UPDATE github_jobs
                        SET status = 'running', attempts = attempts + 1, updated_at = now(),
                            locked_until = now() + make_interval(secs => ?)
                        WHERE id = (SELECT id FROM github_jobs
                                    WHERE (status = 'queued' AND next_attempt_at <= now())
                                       OR (status = 'running' AND locked_until < now())
                                    ORDER BY next_attempt_at, id
                                    LIMIT 1
                                    FOR UPDATE SKIP LOCKED)
                        RETURNING *
                        """)
                .param(LOCK.toSeconds())
                .query((rs, row) -> new QueuedJob(rs.getLong("id"), rs.getInt("attempts"),
                        new WorkflowJobEvent(rs.getLong("installation_id"), rs.getString("repo"), rs.getLong("job_id"),
                                rs.getLong("run_id"), rs.getString("head_sha"), rs.getString("kind"))))
                .optional();
    }

    @Override
    public void done(long id) {
        jdbc.sql("UPDATE github_jobs SET status = 'done', locked_until = NULL, last_error = NULL, updated_at = now() "
                + "WHERE id = ?").param(id).update();
    }

    @Override
    public void retryLater(long id, Duration delay, String error) {
        jdbc.sql("""
                        UPDATE github_jobs
                        SET status = 'queued', locked_until = NULL, last_error = ?, updated_at = now(),
                            next_attempt_at = now() + make_interval(secs => ?)
                        WHERE id = ?
                        """)
                .params(cut(error), delay.toSeconds(), id).update();
    }

    @Override
    public void fail(long id, String error) {
        jdbc.sql("UPDATE github_jobs SET status = 'failed', locked_until = NULL, last_error = ?, updated_at = now() "
                + "WHERE id = ?").params(cut(error), id).update();
    }

    @Override
    public Optional<Instant> nextDue() {
        return jdbc.sql("""
                        SELECT CASE WHEN status = 'queued' THEN next_attempt_at ELSE locked_until END AS due
                        FROM github_jobs WHERE status IN ('queued', 'running')
                        ORDER BY due
                        LIMIT 1
                        """)
                .query((rs, row) -> rs.getObject("due", OffsetDateTime.class).toInstant()).optional();
    }

    private static String cut(String error) {
        return error.length() > MAX_ERROR ? error.substring(0, MAX_ERROR) : error;
    }
}
