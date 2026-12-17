package io.github.svikhyatha.redtrace.analyzer.fingerprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FingerprintTest {
    private static Optional<String> fp(String... lines) {
        return Fingerprint.of(List.of(lines));
    }

    @Test
    void knownSha256() {
        assertEquals(Optional.of("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"), fp("abc"));
    }

    @Test
    void isLowercaseHexOfLength64() {
        String f = fp("[ERROR] boom").orElseThrow();
        assertEquals(64, f.length());
        assertTrue(f.matches("[0-9a-f]{64}"));
    }

    @Test
    void volatileDifferencesGiveTheSameFingerprint() {
        assertEquals(fp("12:00:01 [ERROR] Tests run: 1, Time elapsed: 0.5 s <<< FAILURE!"),
                fp("13:45:59 [ERROR] Tests run: 1, Time elapsed: 9.9 s <<< FAILURE!"));
        assertEquals(fp("see https://github.com/o/r/actions/runs/111111111/job/222222222"),
                fp("see https://github.com/o/r/actions/runs/333333333/job/444444444"));
    }

    @Test
    void realDifferencesGiveDifferentFingerprints() {
        assertNotEquals(fp("Server returned HTTP response code: 429"), fp("Server returned HTTP response code: 503"));
        assertNotEquals(fp("Foo.java:[17] error"), fp("Foo.java:[18] error"));
        assertNotEquals(fp("src/main/A.java:[17] error"), fp("src/main/B.java:[17] error"));
        assertNotEquals(fp("Failed on project alpha"), fp("Failed on project beta"));
        assertNotEquals(fp("a", "b"), fp("b", "a"));
    }

    @Test
    void normalizationIsAppliedBeforeHashing() {
        assertEquals(fp("x 12:00:01 y"), fp("x <TS> y"));
    }

    @Test
    void noEvidenceMeansNoFingerprint() {
        assertEquals(Optional.empty(), Fingerprint.of(List.of()));
        assertEquals(Optional.empty(), fp("", "   "));
    }

    @Test
    void blankLinesAreIgnoredButOthersAreKept() {
        assertEquals(fp("a", "b"), fp("a", "", "  ", "b"));
        assertEquals("a\nb", Fingerprint.canonicalText(List.of("a ", "", " b")));
    }
}
