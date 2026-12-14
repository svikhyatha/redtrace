package io.github.svikhyatha.redtrace.githubclient;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class JavaVersionTest {

    @Test
    void runsOnJava25OrNewer() {
        int feature = Runtime.version().feature();
        assertTrue(feature >= 25, "Expected Java 25 or newer but was " + feature);
    }
}