package io.github.svikhyatha.redtrace.harvester;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.githubclient.LogLocationPolicy;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HarvesterCliTest {

    @TempDir
    Path temp;

    private StubGitHub stub;
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    @AfterEach
    void closeStub() {
        if (stub != null) {
            stub.close();
        }
    }

    private PrintStream print(ByteArrayOutputStream bytes) {
        return new PrintStream(bytes, true, UTF_8);
    }

    private void configureStub() {
        stub = new StubGitHub()
                .repo("octo", "demo", 7)
                .runs("octo", "demo", StubGitHub.run(101, 1), StubGitHub.run(102, 1))
                .jobs("octo", "demo", 101, 1, 1, StubGitHub.job(501, "failure"))
                .jobs("octo", "demo", 102, 1, 1, StubGitHub.job(503, "failure"))
                .log(501, "log of job 501\n")
                .log(503, "log of job 503\n");
    }

    @Test
    void invalidArgumentsGiveExitCode2AndTheUsageText() {
        int code = HarvesterMain.run(new String[] {"--bogus"}, print(out), print(err), key -> null);
        assertEquals(2, code);
        assertTrue(err.toString(UTF_8).contains("Usage"));
    }

    @Test
    void missingTokenEnvironmentVariableIsAnErrorThatNamesOnlyTheVariable() {
        int code = HarvesterMain.run(
                new String[] {"--repo", "octo/demo", "--data-dir", temp.toString(), "--token-env", "REDTRACE_TEST_TOKEN"},
                print(out), print(err), key -> null);
        assertEquals(2, code);
        assertTrue(err.toString(UTF_8).contains("REDTRACE_TEST_TOKEN"));
    }

    @Test
    void endToEndAgainstTheStubWritesDataAndAReport() throws IOException {
        configureStub();
        int code = HarvesterMain.run(
                new String[] {"--repo", "octo/demo", "--data-dir", temp.toString(), "--max-requests", "40"},
                print(out), print(err), key -> null, stub.baseUrl(), LogLocationPolicy.allowLoopbackForTests());

        assertEquals(0, code, err.toString(UTF_8));
        assertTrue(out.toString(UTF_8).contains("Requests: API 6, log storage 2"));
        assertTrue(Files.exists(temp.resolve("raw").resolve("7").resolve("logs").resolve("501.meta.json")));
        try (Stream<Path> reports = Files.list(temp.resolve("logs"))) {
            assertEquals(1, reports.filter(p -> p.getFileName().toString().startsWith("harvest-")).count());
        }
        assertFalse(err.toString(UTF_8).contains("Error"));
    }

    @Test
    void exhaustedRequestBudgetGivesExitCode3AndAReport() {
        configureStub();
        int code = HarvesterMain.run(
                new String[] {"--repo", "octo/demo", "--data-dir", temp.toString(), "--max-requests", "3"},
                print(out), print(err), key -> null, stub.baseUrl(), LogLocationPolicy.allowLoopbackForTests());

        assertEquals(3, code);
        assertTrue(out.toString(UTF_8).contains("request budget"));
        assertTrue(out.toString(UTF_8).contains("Requests: API 3"));
    }
}