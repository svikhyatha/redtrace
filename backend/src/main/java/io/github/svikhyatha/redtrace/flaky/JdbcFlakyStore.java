package io.github.svikhyatha.redtrace.flaky;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The flaky rule as SQL over job_runs (V5). A "job" is one (repo, run_id, workflow_name, job_name); its attempts
 * are its rows. Failed attempts whose tests were not read yet (failed_tests NULL) are left out.
 */
@Repository
class JdbcFlakyStore implements FlakyStore {
    /** One row per failed test per failed attempt, plus the facts of its job. */
    private static final String FAILED_TESTS = """
            WITH jobs AS (
                SELECT repo, run_id, workflow_name, job_name,
                       count(DISTINCT run_attempt) AS attempts,
                       max(run_attempt) FILTER (WHERE conclusion = 'success') AS last_pass
                FROM job_runs
                WHERE (?::text IS NULL OR repo = ?)
                GROUP BY repo, run_id, workflow_name, job_name
            ),
            failed AS (
                SELECT r.repo, r.run_id, r.workflow_name, r.job_name, r.run_attempt, r.created_at,
                       t.test, j.attempts, j.last_pass
                FROM job_runs r
                JOIN jobs j USING (repo, run_id, workflow_name, job_name)
                CROSS JOIN LATERAL unnest(r.failed_tests) AS t(test)
                WHERE r.conclusion = 'failure'
            )
            """;

    private final JdbcClient jdbc;

    JdbcFlakyStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public FlakyReport report(String repo) {
        var flaky = flaky(repo, null);
        var consistent = jdbc.sql(FAILED_TESTS + """
                        , per_job AS (
                            SELECT repo, run_id, workflow_name, job_name, test,
                                   count(DISTINCT run_attempt) AS failed_attempts, max(created_at) AS last_seen
                            FROM failed
                            WHERE last_pass IS NULL AND attempts >= 2
                            GROUP BY repo, run_id, workflow_name, job_name, test
                            HAVING count(DISTINCT run_attempt) = max(attempts)
                        )
                        SELECT repo, test, count(*) AS runs, sum(failed_attempts) AS n,
                               max(last_seen) AS last_seen, max(run_id) AS last_run
                        FROM per_job
                        GROUP BY repo, test
                        ORDER BY last_seen DESC
                        LIMIT ?
                        """)
                .params(repo, repo, MAX_LIST)
                .query((rs, row) -> new ConsistentFailure(rs.getString("repo"), rs.getString("test"),
                        rs.getInt("runs"), rs.getInt("n"), time(rs), runUrl(rs)))
                .list();
        return new FlakyReport(flaky, consistent);
    }

    @Override
    public List<FlakyTest> known(String repo, Collection<String> tests) {
        return tests.isEmpty() ? List.of() : flaky(repo, tests.toArray(String[]::new));
    }

    @Override
    public RunFlaky forJob(String repo, long runId, String workflowName, String jobName, int passedAttempt) {
        List<String[]> attempts = jdbc.sql("""
                        SELECT failed_tests FROM job_runs
                        WHERE repo = ? AND run_id = ? AND workflow_name = ? AND job_name = ?
                          AND conclusion = 'failure' AND run_attempt < ?
                        ORDER BY run_attempt
                        """)
                .params(repo, runId, workflowName, jobName, passedAttempt)
                .query((rs, row) -> {
                    java.sql.Array a = rs.getArray("failed_tests");
                    return a == null ? null : (String[]) a.getArray();
                })
                .list();
        boolean pending = false;
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String[] tests : attempts) {
            if (tests == null) {
                pending = true;
                continue;
            }
            Arrays.stream(tests).forEach(t -> counts.merge(t, 1, Integer::sum));
        }
        return new RunFlaky(pending, counts);
    }

    /** Flaky tests of one repository or all; only the named tests if tests is not null. */
    private List<FlakyTest> flaky(String repo, String[] tests) {
        return jdbc.sql(FAILED_TESTS + """
                        SELECT repo, test, count(*) AS n, count(DISTINCT run_id) AS runs,
                               max(created_at) AS last_seen, max(run_id) AS last_run
                        FROM failed
                        WHERE last_pass IS NOT NULL AND run_attempt < last_pass
                          AND (?::text[] IS NULL OR test = ANY (?::text[]))
                        GROUP BY repo, test
                        ORDER BY n DESC, last_seen DESC
                        LIMIT ?
                        """)
                .params(repo, repo, tests, tests, MAX_LIST)
                .query((rs, row) -> new FlakyTest(rs.getString("repo"), rs.getString("test"), rs.getInt("n"),
                        rs.getInt("runs"), time(rs), runUrl(rs)))
                .list();
    }

    private static Instant time(ResultSet rs) throws SQLException {
        return rs.getObject("last_seen", OffsetDateTime.class).toInstant();
    }

    private static String runUrl(ResultSet rs) throws SQLException {
        return "https://github.com/" + rs.getString("repo") + "/actions/runs/" + rs.getLong("last_run");
    }
}
