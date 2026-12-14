package io.github.svikhyatha.redtrace.harvester;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HarvesterMainTest {

    @Test
    void bannerNamesTheTool() {
        assertTrue(HarvesterMain.banner().contains("harvester"));
    }

    @Test
    void runsOnJava25OrNewer() {
        int feature = Runtime.version().feature();
        assertTrue(feature >= 25, "Expected Java 25 or newer but was " + feature);
    }
}