package io.github.svikhyatha.redtrace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyzer.LogCleaner;
import io.github.svikhyatha.redtrace.analyzer.analysis.AnalyzerV2;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The example logs on the submit page are named after the class they should get. They are made up for
 * the demo and are not evaluation data.
 */
class ExampleLogsTest {
    @ParameterizedTest
    @EnumSource(value = FailureClass.class, names = {"CODE_REGRESSION", "STATIC_ANALYSIS",
            "DEPENDENCY_RESOLUTION", "INFRA_NETWORK", "CONFIG_WORKFLOW", "UNKNOWN"})
    void exampleGetsTheClassInItsName(FailureClass expected) throws IOException {
        String log = Files.readString(Path.of("..", "frontend", "src", "examples", expected + ".txt"));
        assertEquals(expected, new AnalyzerV2().analyzeFull(LogCleaner.cleanLines(log)).failureClass());
    }

    @Test
    void styleExampleShowsTheLineThatNamesTheFile() throws IOException {
        String log = Files.readString(Path.of("..", "frontend", "src", "examples", "STATIC_ANALYSIS.txt"));
        String first = new AnalyzerV2().analyzeFull(LogCleaner.cleanLines(log)).evidence().get(0);
        assertTrue(first.contains("Cart.java:[31,5]"), first);
    }
}
