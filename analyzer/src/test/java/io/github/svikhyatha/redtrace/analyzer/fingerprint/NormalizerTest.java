package io.github.svikhyatha.redtrace.analyzer.fingerprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Every rule has a positive test (volatile part changes) and a negative one (a real difference stays). */
class NormalizerTest {
    private static String n(String s) {
        return Normalizer.normalize(s);
    }

    private static void same(String s) {
        assertEquals(s, n(s));
    }

    private static final String SHA40 = "0123456789abcdef0123456789abcdef01234567";
    private static final String SHA64 = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    // ANSI
    @Test
    void ansiRemoved() {
        assertEquals("red x", n("\u001B[31mred\u001B[0m x"));
    }

    @Test
    void bracketTextWithoutEscapeStays() {
        same("[31m not a color code [0m");
        same("[ERROR] [WARNING] [INFO]");
    }

    // timestamps
    @Test
    void isoTimestampsReplaced() {
        assertEquals("Finished at: <TS>", n("Finished at: 2026-12-17T23:20:44+05:30"));
        assertEquals("<TS> ERROR x", n("2026-01-01 12:00:00,123 ERROR x"));
        assertEquals("at <TS>", n("at 2026-01-01T00:00:00.1234567Z"));
    }

    @Test
    void timeOfDayReplaced() {
        assertEquals("<TS> [main] ERROR boom", n("12:00:01.123 [main] ERROR boom"));
    }

    @Test
    void datesVersionsPortsAndAddressesStay() {
        same("released on 2026-01-01");
        same("snapshot 1.0-20260101.120000-1");
        same("connect to localhost:8080 failed");
        same("connect to 10.0.0.1:5432 failed");
        same("Foo.java:[12,34] cannot find symbol");
        same("Foo.java:12:34: error");
    }

    // durations
    @Test
    void measuredDurationsReplaced() {
        assertEquals("Tests run: 10, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: <DUR> <<< FAILURE!",
                n("Tests run: 10, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 0.915 s <<< FAILURE!"));
        assertEquals("Total time:  <DUR>", n("Total time:  6.001 s"));
        assertEquals("Total time: <DUR>", n("Total time: 01:02 min"));
    }

    @Test
    void configuredLimitsAndCountsStay() {
        same("Request timed out after 30000 ms");
        same("Read timed out");
        same("Tests run: 10, Failures: 1");
        same("Total time without a number");
    }

    // SHAs
    @Test
    void commitShasReplaced() {
        assertEquals("commit <SHA>", n("commit " + SHA40));
        assertEquals("https://github.com/o/r/commit/<SHA>", n("https://github.com/o/r/commit/" + SHA40));
        assertEquals("sha: <SHA>", n("sha: " + SHA40));
        assertEquals("pkg@<SHA>", n("pkg@" + SHA40));
        assertEquals("HEAD is now at <SHA> message", n("HEAD is now at " + SHA40 + " message"));
        assertEquals("HEAD is now at <SHA> message", n("HEAD is now at abc1234 message"));
        assertEquals("commit <SHA> fixed", n("commit abc1234 fixed"));
    }

    @Test
    void checksumsAndPlainWordsStay() {
        same("sha256: " + SHA64);
        same("sha1: " + SHA40);
        same("expected " + SHA40 + " but was something else");
        same("commit message was empty");
        same("commit defaced the file");
    }

    // run, job and attempt ids
    @Test
    void githubIdsReplaced() {
        assertEquals("https://github.com/o/r/actions/runs/<ID>/job/<ID>",
                n("https://github.com/o/r/actions/runs/49295059980/job/54321098765"));
        assertEquals("https://github.com/o/r/actions/runs/<ID>/attempts/<ID>",
                n("https://github.com/o/r/actions/runs/49295059980/attempts/2"));
        assertEquals("run_id=<ID>", n("run_id=49295059980"));
        assertEquals("GITHUB_RUN_ATTEMPT=<ID>", n("GITHUB_RUN_ATTEMPT=2"));
    }

    @Test
    void otherNumbersStay() {
        same("Tests run: 49295059980");
        same("see /job/foo/bar for details");
        same("job 7 failed");
        same("retried 3 times, exit code 137");
        same("Server returned HTTP response code: 429 for URL: https://repo.maven.apache.org/x");
    }

    // temporary names
    @Test
    void randomTempNamesReplaced() {
        assertEquals("/home/runner/work/_temp/<TMP>/step.sh",
                n("/home/runner/work/_temp/3f2a9c1e-8d4b-4c7a-9e11-0123456789ab/step.sh"));
        assertEquals("/tmp/junit<TMP>/data", n("/tmp/junit1234567890123456789/data"));
        assertEquals("/tmp/tmp.<TMP>/x", n("/tmp/tmp.AbC123xyZ/x"));
        assertEquals("surefire<TMP>tmp", n("surefire1234567890tmp"));
    }

    @Test
    void projectPathsAndModuleNamesStay() {
        same("/home/runner/work/zookeeper/zookeeper/zookeeper-jute/target/javadoc-bundle-options");
        same("src/test/java/org/apache/zookeeper/server/ServerCnxnFactoryTest.java");
        same("target/surefire-reports/TEST-Foo.xml");
        same("junit-jupiter-engine-5.10.0.jar");
        same("/home/runner/work/_temp/_runner_file_commands/step_summary");
        same("[ERROR] Failed to execute goal org.apache.maven.plugins:maven-checkstyle-plugin:3.6.0:check (check-style) on project accumulo");
    }

    // addresses and object hashes
    @Test
    void addressesAndIdentityHashesReplaced() {
        assertEquals("at 0x<ADDR>", n("at 0x00007f8a1c0b2d40"));
        assertEquals("org.example.Foo@<HASH> failed", n("org.example.Foo@1a2b3c4d failed"));
        assertEquals("[B@<HASH>", n("[B@6d06d69c"));
    }

    @Test
    void shortHexEmailsAndAnnotationsStay() {
        same("magic 0xCAFEBABE");
        same("flag 0x1F");
        same("user@example.com");
        same("dev.team@decade.com");
        same("@Test failed");
        same("org.example.Foo@1a2b3c4dxyz");
    }

    // general
    @Test
    void idempotent() {
        String s = "2026-01-01T00:00:00Z run_id=12345 commit abc1234 at 0x00007f8a1c0b2d40 Foo@1a2b3c4d Time elapsed: 1.5 s";
        assertEquals(n(s), n(n(s)));
    }

    @Test
    void nullRejected() {
        assertThrows(NullPointerException.class, () -> Normalizer.normalize(null));
    }
}
