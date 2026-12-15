package io.github.svikhyatha.redtrace.harvester;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArtifactStoreTest {

    @TempDir
    Path temp;

    @Test
    void writesAtomicallyAndNeverOverwrites() throws IOException {
        ArtifactStore store = new ArtifactStore(temp);
        Path file = store.runFile(7, 101, 1);
        assertTrue(store.writeIfAbsent(file, "first"));
        assertFalse(store.writeIfAbsent(file, "second"));
        assertEquals("first", store.read(file));
        assertFalse(Files.exists(Path.of(file + ".part")));
    }

    @Test
    void replacesAStalePartFile() throws IOException {
        ArtifactStore store = new ArtifactStore(temp);
        Path file = store.repoFile(7);
        Files.createDirectories(file.getParent());
        Files.writeString(Path.of(file + ".part"), "junk from a crash");
        assertTrue(store.writeIfAbsent(file, "{}"));
        assertEquals("{}", store.read(file));
        assertFalse(Files.exists(Path.of(file + ".part")));
    }

    @Test
    void rejectsNonPositiveIdsAndBadStamps() {
        ArtifactStore store = new ArtifactStore(temp);
        assertThrows(IllegalArgumentException.class, () -> store.repoFile(0));
        assertThrows(IllegalArgumentException.class, () -> store.runFile(7, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> store.jobsFile(7, 5, 0));
        assertThrows(IllegalArgumentException.class, () -> store.logFile(7, 0));
        assertThrows(IllegalArgumentException.class, () -> store.reportFile("../evil"));
        assertThrows(IllegalArgumentException.class, () -> store.reportFile(null));
    }

    @Test
    void layoutIsAsDocumented() {
        ArtifactStore store = new ArtifactStore(temp);
        assertEquals("raw/7/repo.json", store.relative(store.repoFile(7)));
        assertEquals("raw/7/runs/101-2.json", store.relative(store.runFile(7, 101, 2)));
        assertEquals("raw/7/jobs/101-2.json", store.relative(store.jobsFile(7, 101, 2)));
        assertEquals("raw/7/logs/501.log.gz", store.relative(store.logFile(7, 501)));
        assertEquals("raw/7/logs/501.meta.json", store.relative(store.logMetaFile(7, 501)));
        assertEquals("logs/harvest-20261215-100000.txt", store.relative(store.reportFile("20261215-100000")));
    }
}