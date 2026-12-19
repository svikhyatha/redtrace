package io.github.svikhyatha.redtrace.analyses;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class AnalysisServiceTest {
    private final AnalysisService service = new AnalysisService();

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
        assertEquals(service.analyze(unix), service.analyze(unix.replace("\n", "\r\n")));
    }

    @Test
    void unrecognisedLogIsUnknown() {
        AnalysisResponse r = service.analyze("hello");
        assertEquals("UNKNOWN", r.failureClass());
        assertEquals(List.of("hello"), r.evidence());
    }
}
