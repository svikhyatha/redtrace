package io.github.svikhyatha.redtrace.analyzer.eval;

import io.github.svikhyatha.redtrace.analyzer.analysis.Analyzer;
import io.github.svikhyatha.redtrace.analyzer.analysis.AnalyzerV1;
import io.github.svikhyatha.redtrace.analyzer.baseline.AlwaysUnknownBaseline;
import io.github.svikhyatha.redtrace.analyzer.baseline.FirstErrorLineBaseline;
import io.github.svikhyatha.redtrace.analyzer.baseline.KeywordBaseline;
import io.github.svikhyatha.redtrace.analyzer.baseline.KeywordRules;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.function.Function;

/**
 * Runs B0, B1, B2, A0 and A1 on one split of Set B. The dev split is printed and can be run any time.
 *
 * The held-out split is run once, at M5, with frozen rules. It is refused until rules-frozen.txt exists
 * in the Set B folder, and its report goes to a new file, so a second run to the same file is refused.
 * All logs are loaded and scored before anything is written, so a run that fails shows no result.
 */
public final class SetBMain {
    public static final String DATASET = "Set B dev";
    static final String FROZEN_FILE = "rules-frozen.txt";

    private SetBMain() {}

    public static void main(String[] args) throws IOException {
        int code = run(args, new PrintStream(System.out, true, StandardCharsets.UTF_8), System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    static int run(String[] args, PrintStream out, PrintStream err) throws IOException {
        boolean dev = args.length == 4 && args[3].equals("dev");
        boolean heldOut = args.length == 5 && args[3].equals("heldout");
        if (!dev && !heldOut) {
            err.println("usage: SetBMain <set-b dir> <data dir> <b2 keyword file> dev");
            err.println("   or: SetBMain <set-b dir> <data dir> <b2 keyword file> heldout <new report file>");
            return 2;
        }
        Path setB = Path.of(args[0]);
        if (dev) {
            List<SetAJob> jobs = SetBLoader.load(setB, Path.of(args[1]), "dev");
            out.print(render(DATASET, jobs, KeywordRules.load(Path.of(args[2]))));
            return 0;
        }
        KeywordRules rules = KeywordRules.load(Path.of(args[2]));
        return heldOut(setB, Path.of(args[1]), Path.of(args[4]), jobs -> render(Report.HELD_OUT, jobs, rules), out, err);
    }

    /** The locks of D-059, shared with Set C: frozen rules, a new report file, and nothing written on failure. */
    static int heldOut(Path setDir, Path dataDir, Path report, Function<List<SetAJob>, String> render,
                       PrintStream out, PrintStream err) throws IOException {
        Path frozen = setDir.resolve(FROZEN_FILE);
        if (!Files.isRegularFile(frozen)) {
            err.println("refused: the held-out split is run once, after the rules are frozen (no " + FROZEN_FILE + ")");
            return 2;
        }
        if (Files.exists(report)) {
            err.println("refused: the report file already exists, and the held-out split is run only once: " + report);
            return 2;
        }
        List<SetAJob> jobs = SetBLoader.load(setDir, dataDir, "heldout");
        String text = "Rules frozen: " + Files.readString(frozen).strip() + "\n\n" + render.apply(jobs);
        Files.writeString(report, text, StandardOpenOption.CREATE_NEW);
        out.println("held-out report written to " + report);
        return 0;
    }

    public static String render(String dataset, List<SetAJob> jobs, KeywordRules rules) {
        KeywordBaseline b2 = new KeywordBaseline(rules);
        StringBuilder sb = new StringBuilder();
        sb.append(Report.format(dataset, "B0", Scorer.run(jobs, new AlwaysUnknownBaseline(), 0), true, false)).append('\n');
        sb.append(Report.format(dataset, "B1", Scorer.run(jobs, new FirstErrorLineBaseline(), 1), false, true)).append('\n');
        List<JobOutcome> b2Outcomes = Scorer.run(jobs, b2, 1);
        sb.append(Report.format(dataset, "B2", b2Outcomes, true, true)).append('\n');
        sb.append(B2Robustness.format(B2Robustness.analyze(b2, rules, jobs))).append('\n');
        sb.append(GroupingCheck.format(dataset, "B2", GroupingCheck.analyze(b2Outcomes))).append('\n');
        List<JobOutcome> a0Outcomes = Scorer.run(jobs, new Analyzer(), 10);
        sb.append(Report.format(dataset, "A0", a0Outcomes, true, true)).append('\n');
        sb.append(GroupingCheck.format(dataset, "A0", GroupingCheck.analyze(a0Outcomes))).append('\n');
        List<JobOutcome> a1Outcomes = Scorer.run(jobs, new AnalyzerV1(), 10);
        sb.append(Report.format(dataset, "A1", a1Outcomes, true, true)).append('\n');
        sb.append(GroupingCheck.format(dataset, "A1", GroupingCheck.analyze(a1Outcomes)));
        return sb.toString();
    }
}
