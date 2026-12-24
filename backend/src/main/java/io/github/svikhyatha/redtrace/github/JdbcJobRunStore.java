package io.github.svikhyatha.redtrace.github;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** job_runs in PostgreSQL (V5__create_job_runs.sql). */
@Repository
class JdbcJobRunStore implements JobRunStore {
    private final JdbcClient jdbc;

    JdbcJobRunStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean record(FinishedJob j) {
        // A passed job has no failed tests; a failed job's tests stay NULL until its log is read.
        return jdbc.sql("""
                        INSERT INTO job_runs (job_id, repo, run_id, run_attempt, workflow_name, job_name, head_sha,
                                              conclusion, failed_tests)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, CASE WHEN ? THEN NULL ELSE '{}'::text[] END)
                        ON CONFLICT (job_id) DO NOTHING
                        """)
                .params(j.jobId(), j.repo(), j.runId(), j.runAttempt(), j.workflowName(), j.jobName(), j.headSha(),
                        j.failed() ? "failure" : "success", j.failed())
                .update() == 1;
    }

    @Override
    public boolean needsFailedTests(long jobId) {
        return jdbc.sql("SELECT count(*) FROM job_runs WHERE job_id = ? AND conclusion = 'failure' AND failed_tests IS NULL")
                .param(jobId).query(Long.class).single() > 0;
    }

    @Override
    public void setFailedTests(long jobId, List<String> tests) {
        jdbc.sql("UPDATE job_runs SET failed_tests = ? WHERE job_id = ?")
                .params(tests.toArray(String[]::new), jobId)
                .update();
    }

    @Override
    public java.util.Optional<JobRun> find(long jobId) {
        return jdbc.sql("""
                        SELECT job_id, repo, run_id, run_attempt, workflow_name, job_name, head_sha, conclusion,
                               failed_tests, created_at
                        FROM job_runs WHERE job_id = ?
                        """)
                .param(jobId).query((rs, row) -> map(rs)).optional();
    }

    @Override
    public List<String> failedTests(long jobId) {
        return find(jobId).map(JobRun::failedTests).filter(t -> t != null).orElse(List.of());
    }

    @Override
    public boolean hadFailedAttempt(FinishedJob p) {
        return jdbc.sql("""
                        SELECT count(*) FROM job_runs
                        WHERE repo = ? AND run_id = ? AND workflow_name = ? AND job_name = ?
                          AND run_attempt < ? AND conclusion = 'failure'
                        """)
                .params(p.repo(), p.runId(), p.workflowName(), p.jobName(), p.runAttempt())
                .query(Long.class).single() > 0;
    }

    @Override
    public List<JobRun> recent(String repo) {
        return jdbc.sql("""
                        SELECT job_id, repo, run_id, run_attempt, workflow_name, job_name, head_sha, conclusion,
                               failed_tests, created_at
                        FROM job_runs
                        WHERE (?::text IS NULL OR repo = ?)
                        ORDER BY id DESC
                        LIMIT ?
                        """)
                .params(repo, repo, MAX_LIST)
                .query((rs, row) -> map(rs))
                .list();
    }

    private static JobRun map(ResultSet rs) throws SQLException {
        Array tests = rs.getArray("failed_tests");
        return new JobRun(rs.getLong("job_id"), rs.getString("repo"), rs.getLong("run_id"), rs.getInt("run_attempt"),
                rs.getString("workflow_name"), rs.getString("job_name"), rs.getString("head_sha"),
                rs.getString("conclusion"),
                tests == null ? null : Arrays.asList((String[]) tests.getArray()),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
