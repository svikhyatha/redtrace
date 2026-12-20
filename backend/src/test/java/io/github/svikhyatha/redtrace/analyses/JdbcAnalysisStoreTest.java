package io.github.svikhyatha.redtrace.analyses;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs the real SQL against PostgreSQL. Skipped unless REDTRACE_DB_TEST=true, so a plain test run
 * needs no database. Flyway creates the table if it is missing; the test rows are rolled back.
 */
@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "REDTRACE_DB_TEST", matches = "true")
class JdbcAnalysisStoreTest {
    @Autowired
    private AnalysisStore store;
    @Autowired
    private JdbcClient jdbc;

    private Map<String, Object> row(long id) {
        return jdbc.sql("SELECT * FROM analyses WHERE id = ?").param(id).query().singleRow();
    }

    @Test
    void allFieldsAreStored() throws Exception {
        AnalysisResponse r = store.save(new AnalysisResult(FailureClass.CODE_REGRESSION,
                List.of(FailureClass.INFRA_NETWORK), List.of("a \"quoted\", {line}", "\u2717 failed \u65e5\u672c"),
                Optional.of("abc"), "Run x"));
        assertNotNull(r.createdAt());
        Map<String, Object> row = row(r.id());
        assertEquals("CODE_REGRESSION", row.get("failure_class"));
        assertArrayEquals(new String[] {"INFRA_NETWORK"},
                (Object[]) ((java.sql.Array) row.get("also_matched")).getArray());
        assertArrayEquals(r.evidence().toArray(), (Object[]) ((java.sql.Array) row.get("evidence")).getArray());
        assertEquals("abc", row.get("fingerprint"));
        assertEquals("Run x", row.get("failing_step"));
    }

    @Test
    void missingFingerprintAndStepAreStoredAsNull() {
        AnalysisResponse r = store.save(
                new AnalysisResult(FailureClass.UNKNOWN, List.of(), List.of(), Optional.empty(), null));
        Map<String, Object> row = row(r.id());
        assertNull(row.get("fingerprint"));
        assertNull(row.get("failing_step"));
    }
}
