package io.github.svikhyatha.redtrace.analyzer.cli;

import io.github.svikhyatha.redtrace.analyzer.LogCleaner;
import io.github.svikhyatha.redtrace.analyzer.analysis.AnalysisResult;
import io.github.svikhyatha.redtrace.analyzer.analysis.Analyzer;
import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Command line: one log file in, JSON out. Exit code 0 on success, 2 on wrong usage, 1 when the
 * file cannot be read (missing, too large, not valid UTF-8). Errors are one line on stderr.
 */
public final class AnalyzerCli {
    static final long MAX_BYTES = 50L * 1024 * 1024;

    private AnalyzerCli() {}

    public static void main(String[] args) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        System.exit(run(args, MAX_BYTES, out, System.err));
    }

    static int run(String[] args, long maxBytes, PrintStream out, PrintStream err) {
        if (args.length != 1) {
            err.println("usage: AnalyzerCli <log file>");
            return 2;
        }
        Path file = Path.of(args[0]);
        String text;
        try {
            if (!Files.isRegularFile(file)) {
                err.println("error: not a readable file: " + file);
                return 1;
            }
            if (Files.size(file) > maxBytes) {
                err.println("error: file is larger than " + maxBytes + " bytes: " + file);
                return 1;
            }
            text = decode(Files.readAllBytes(file));
        } catch (CharacterCodingException e) {
            err.println("error: file is not valid UTF-8: " + file);
            return 1;
        } catch (IOException e) {
            err.println("error: cannot read file: " + file);
            return 1;
        }
        out.print(toJson(new Analyzer().analyzeFull(LogCleaner.cleanLines(text))));
        return 0;
    }

    private static String decode(byte[] data) throws CharacterCodingException {
        String text = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(data)).toString();
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    static String toJson(AnalysisResult r) {
        StringBuilder sb = new StringBuilder("{\n");
        sb.append("  \"failureClass\": ").append(Json.quote(r.failureClass().name())).append(",\n");
        sb.append("  \"alsoMatched\": ").append(array(r.alsoMatched().stream().map(FailureClass::name).toList())).append(",\n");
        sb.append("  \"failingStep\": ").append(r.failingStep() == null ? "null" : Json.quote(r.failingStep())).append(",\n");
        sb.append("  \"evidence\": ").append(array(r.evidence())).append(",\n");
        sb.append("  \"fingerprint\": ").append(r.fingerprint().map(Json::quote).orElse("null")).append("\n");
        return sb.append("}\n").toString();
    }

    private static String array(List<String> items) {
        if (items.isEmpty()) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[\n");
        for (int i = 0; i < items.size(); i++) {
            sb.append("    ").append(Json.quote(items.get(i))).append(i + 1 < items.size() ? ",\n" : "\n");
        }
        return sb.append("  ]").toString();
    }
}
