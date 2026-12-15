package io.github.svikhyatha.redtrace.githubclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class LinkHeaderTest {

    private static Optional<String> next(String header) {
        return LinkHeader.nextPath(Optional.ofNullable(header));
    }

    @Test
    void findsNextAndConvertsItToAPathWithQuery() {
        String header = "<https://api.github.com/repositories/1/actions/runs?per_page=100&page=2>; rel=\"next\", "
                + "<https://api.github.com/repositories/1/actions/runs?per_page=100&page=5>; rel=\"last\"";
        assertEquals(Optional.of("/repositories/1/actions/runs?per_page=100&page=2"), next(header));
    }

    @Test
    void keepsPercentEncodingInTheQuery() {
        String header = "<https://api.github.com/x?created=%3E%3D2026-12-01&page=2>; rel=\"next\"";
        assertEquals(Optional.of("/x?created=%3E%3D2026-12-01&page=2"), next(header));
    }

    @Test
    void nextMayFollowOtherRelations() {
        String header = "<https://api.github.com/x?page=1>; rel=\"prev\", "
                + "<https://api.github.com/x?page=3>; rel=\"next\", "
                + "<https://api.github.com/x?page=9>; rel=\"last\"";
        assertEquals(Optional.of("/x?page=3"), next(header));
    }

    @Test
    void lastPageHasNoNext() {
        String header = "<https://api.github.com/x?page=1>; rel=\"first\", "
                + "<https://api.github.com/x?page=4>; rel=\"prev\"";
        assertTrue(next(header).isEmpty());
    }

    @Test
    void missingOrBlankHeaderMeansNoNext() {
        assertTrue(next(null).isEmpty());
        assertTrue(next("   ").isEmpty());
    }

    @Test
    void malformedNextLinkFailsLoudly() {
        assertThrows(IllegalStateException.class, () -> next("<http://[bad>; rel=\"next\""));
        assertThrows(IllegalStateException.class, () -> next("<>; rel=\"next\""));
    }

    @Test
    void unparseableHeaderFailsLoudly() {
        assertThrows(IllegalStateException.class, () -> next("garbage"));
    }
}