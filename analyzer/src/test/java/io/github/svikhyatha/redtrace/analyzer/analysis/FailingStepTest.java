package io.github.svikhyatha.redtrace.analyzer.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FailingStepTest {
    @Test
    void regionRunsFromTheLastRunGroupToTheMarker() {
        List<String> log = List.of("##[group]Run first", "x", "##[endgroup]", "##[group]Run mvn verify",
                "[ERROR] boom", "##[error]Process completed with exit code 1.", "##[group]Post cleanup", "after");
        FailingStep s = FailingStep.find(log).orElseThrow();
        assertEquals("Run mvn verify", s.stepName());
        assertEquals(List.of("##[group]Run mvn verify", "[ERROR] boom", "##[error]Process completed with exit code 1."), s.lines());
    }

    @Test
    void firstExitMarkerWinsOverLaterOnes() {
        List<String> log = List.of("##[group]Run a", "##[error]Process completed with exit code 2.",
                "##[group]Run b", "##[error]Process completed with exit code 1.");
        FailingStep s = FailingStep.find(log).orElseThrow();
        assertEquals("Run a", s.stepName());
        assertEquals(2, s.lines().size());
    }

    @Test
    void exitMarkerIsPreferredOverAnEarlierErrorAnnotation() {
        List<String> log = List.of("##[group]Run a", "##[error]Exception in thread main", "more",
                "##[error]Process completed with exit code 1.");
        assertEquals(4, FailingStep.find(log).orElseThrow().lines().size());
    }

    @Test
    void anyErrorAnnotationIsUsedWhenThereIsNoExitMarker() {
        List<String> log = List.of("##[group]Run a", "x", "##[error]Something bad");
        assertEquals(3, FailingStep.find(log).orElseThrow().lines().size());
    }

    @Test
    void noMarkerMeansNoFailingStep() {
        assertEquals(Optional.empty(), FailingStep.find(List.of("##[group]Run a", "[ERROR] boom")));
        assertEquals(Optional.empty(), FailingStep.find(List.of()));
    }

    @Test
    void markerWithoutRunGroupStartsAtTheBeginning() {
        FailingStep s = FailingStep.find(List.of("a", "b", "##[error]Process completed with exit code 1.")).orElseThrow();
        assertNull(s.stepName());
        assertEquals(3, s.lines().size());
    }

    @Test
    void innerGroupsDoNotSplitTheStep() {
        List<String> log = List.of("##[group]Run mvn", "##[group]Inner section", "[ERROR] boom",
                "##[error]Process completed with exit code 1.");
        FailingStep s = FailingStep.find(log).orElseThrow();
        assertEquals("Run mvn", s.stepName());
        assertEquals(4, s.lines().size());
        assertTrue(s.lines().contains("##[group]Inner section"));
    }
}
