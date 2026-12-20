package io.github.svikhyatha.redtrace.analyses;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class AnalysisServiceTest {
    private final FakeAnalysisStore store = new FakeAnalysisStore();
    private final AnalysisService service = new AnalysisService(store);

    @Test
    void curl503IsInfraWithTheCurlLineAsEvidence() {
        AnalysisResponse r = service.analyze("##[group]Run bash scripts/fetch.sh\n"
                + "curl: (22) The requested URL returned error: 503\n"
                + "##[error]Process completed with exit code 22.\n");
        assertEquals("INFRA_NETWORK", r.failureClass());
        assertEquals(List.of("curl: (22) The requested URL returned error: 503"), r.evidence());
        assertNotNull(r.fingerprint());
        assertEquals("Run bash scripts/fetch.sh", r.failingStep());
    }

    @Test
    void windowsLineEndingsGiveTheSameResult() {
        String unix = "##[group]Run x\ncurl: (22) The requested URL returned error: 503\n##[error]Process completed with exit code 22.\n";
        AnalysisResponse a = service.analyze(unix);
        AnalysisResponse b = service.analyze(unix.replace("\n", "\r\n"));
        assertEquals(a.failureClass(), b.failureClass());
        assertEquals(a.evidence(), b.evidence());
        assertEquals(a.fingerprint(), b.fingerprint());
        assertEquals(a.failingStep(), b.failingStep());
    }

    @Test
    void unrecognisedLogIsUnknown() {
        AnalysisResponse r = service.analyze("hello");
        assertEquals("UNKNOWN", r.failureClass());
        assertEquals(List.of("hello"), r.evidence());
    }

    @Test
    void everyAnalysisIsStored() {
        AnalysisResponse first = service.analyze("hello");
        AnalysisResponse second = service.analyze("hello");
        assertEquals(List.of(first, second), store.saved);
    }

    @Test
    void nulCharactersAreRemovedBecausePostgresCannotStoreThem() {
        assertEquals(List.of("hello"), service.analyze("hel\0lo").evidence());
    }
}
