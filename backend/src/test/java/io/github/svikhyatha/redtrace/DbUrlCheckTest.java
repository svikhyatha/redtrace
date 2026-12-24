package io.github.svikhyatha.redtrace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class DbUrlCheckTest {
    @Test
    void goodOrMissingValuesPass() {
        assertNull(DbUrlCheck.problem(null));
        assertNull(DbUrlCheck.problem("jdbc:postgresql://ep-x.aws.neon.tech/neondb?sslmode=require"));
    }

    @Test
    void eachMistakeGetsItsOwnMessage() {
        assertEquals("REDTRACE_DB_URL is set but empty.", DbUrlCheck.problem(""));
        assertEquals("REDTRACE_DB_URL has a space or line break at its start or end.",
                DbUrlCheck.problem(" jdbc:postgresql://h/db"));
        assertEquals("REDTRACE_DB_URL starts with a quote mark; remove the quotes.",
                DbUrlCheck.problem("\"jdbc:postgresql://h/db\""));
        assertEquals("REDTRACE_DB_URL must start with jdbc:postgresql:// but starts with postgresql://.",
                DbUrlCheck.problem("postgresql://neondb_owner:TOPSECRET@h/db"));
    }

    @Test
    void aPasswordIsNeverShown() {
        String m1 = DbUrlCheck.problem("postgresql://neondb_owner:TOPSECRET@h/db");
        String m2 = DbUrlCheck.problem("jdbc:postgresql://neondb_owner:TOPSECRET@h/db");
        String m3 = DbUrlCheck.problem("neondb_owner:TOPSECRET@h/db");
        for (String m : new String[] {m1, m2, m3}) {
            assertFalse(m.contains("TOPSECRET"), m);
            assertFalse(m.contains("neondb_owner"), m);
        }
    }
}
