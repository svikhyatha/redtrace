package io.github.svikhyatha.redtrace.analyses;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.time.OffsetDateTime;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Keeps analyses in the PostgreSQL table created by V1__create_analyses.sql. */
@Repository
public class JdbcAnalysisStore implements AnalysisStore {
    private final JdbcClient jdbc;

    public JdbcAnalysisStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public AnalysisResponse save(AnalysisResult r) {
        return jdbc.sql("""
                        INSERT INTO analyses (failure_class, also_matched, evidence, fingerprint, failing_step)
                        VALUES (?, ?, ?, ?, ?)
                        RETURNING id, created_at
                        """)
                .param(r.failureClass().name())
                .param(r.alsoMatched().stream().map(FailureClass::name).toArray(String[]::new))
                .param(r.evidence().toArray(String[]::new))
                .param(r.fingerprint().orElse(null))
                .param(r.failingStep())
                .query((rs, row) -> AnalysisResponse.from(rs.getLong("id"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(), r))
                .single();
    }
}
