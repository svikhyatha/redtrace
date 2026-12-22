package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Keeps analyses in the PostgreSQL table created by the Flyway files in db/migration. */
@Repository
public class JdbcAnalysisStore implements AnalysisStore {
    private final JdbcClient jdbc;

    public JdbcAnalysisStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public AnalysisResponse save(AnalysisResult r, String runUrl) {
        return jdbc.sql("""
                        INSERT INTO analyses (failure_class, also_matched, evidence, fingerprint, failing_step, run_url)
                        VALUES (?, ?, ?, ?, ?, ?)
                        RETURNING *
                        """)
                .param(r.failureClass().name())
                .param(r.alsoMatched().stream().map(FailureClass::name).toArray(String[]::new))
                .param(r.evidence().toArray(String[]::new))
                .param(r.fingerprint().orElse(null))
                .param(r.failingStep())
                .param(runUrl)
                .query(JdbcAnalysisStore::analysis)
                .single();
    }

    @Override
    public Optional<AnalysisResponse> findGitHubJob(long jobId) {
        return jdbc.sql("SELECT * FROM analyses WHERE github_job_id = ?").param(jobId)
                .query(JdbcAnalysisStore::analysis).optional();
    }

    @Override
    public Optional<AnalysisResponse> saveGitHubJob(AnalysisResult r, String runUrl, String repo, long jobId) {
        return jdbc.sql("""
                        INSERT INTO analyses (failure_class, also_matched, evidence, fingerprint, failing_step, run_url,
                                              github_repo, github_job_id)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (github_job_id) DO NOTHING
                        RETURNING *
                        """)
                .param(r.failureClass().name())
                .param(r.alsoMatched().stream().map(FailureClass::name).toArray(String[]::new))
                .param(r.evidence().toArray(String[]::new))
                .param(r.fingerprint().orElse(null))
                .param(r.failingStep())
                .param(runUrl)
                .param(repo)
                .param(jobId)
                .query(JdbcAnalysisStore::analysis)
                .optional();
    }

    @Override
    public Optional<AnalysisResponse> findById(long id) {
        return jdbc.sql("SELECT * FROM analyses WHERE id = ?").param(id)
                .query(JdbcAnalysisStore::analysis).optional();
    }

    @Override
    public List<AnalysisResponse> findRecent() {
        return jdbc.sql("SELECT * FROM analyses ORDER BY id DESC LIMIT ?").param(MAX_ROWS)
                .query(JdbcAnalysisStore::analysis).list();
    }

    @Override
    public List<GroupResponse> findGroups() {
        return jdbc.sql("""
                        SELECT g.*, a.failure_class, a.evidence
                        FROM (SELECT fingerprint, count(DISTINCT coalesce(run_url, id::text)) AS size,
                                     min(created_at) AS first_seen,
                                     max(created_at) AS last_seen, max(id) AS latest_id
                              FROM analyses
                              WHERE fingerprint IS NOT NULL
                              GROUP BY fingerprint) g
                        JOIN analyses a ON a.id = g.latest_id
                        ORDER BY g.size DESC, g.latest_id DESC
                        LIMIT ?
                        """)
                .param(MAX_ROWS)
                .query((rs, row) -> new GroupResponse(rs.getString("fingerprint"), rs.getLong("size"),
                        time(rs, "first_seen"), time(rs, "last_seen"), rs.getLong("latest_id"),
                        rs.getString("failure_class"), strings(rs, "evidence")))
                .list();
    }

    private static AnalysisResponse analysis(ResultSet rs, int row) throws SQLException {
        return new AnalysisResponse(rs.getLong("id"), time(rs, "created_at"), rs.getString("failure_class"),
                strings(rs, "also_matched"), strings(rs, "evidence"), rs.getString("fingerprint"),
                rs.getString("failing_step"), rs.getString("run_url"));
    }

    private static Instant time(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static List<String> strings(ResultSet rs, String column) throws SQLException {
        return List.of((String[]) rs.getArray(column).getArray());
    }
}
