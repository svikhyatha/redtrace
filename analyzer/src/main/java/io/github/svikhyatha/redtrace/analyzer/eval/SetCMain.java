package io.github.svikhyatha.redtrace.analyzer.eval;

import io.github.svikhyatha.redtrace.analyzer.analysis.AnalyzerV2;
import io.github.svikhyatha.redtrace.analyzer.baseline.KeywordRules;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Evaluation of A2 (D-063, D-064). "dev" scores A2 alone on all 30 Set B jobs, which are its development
 * data. "heldout" scores every baseline and analyzer on Set C, once, behind the same locks as Set B.
 */
public final class SetCMain {
    static final String DEV = "Set B (all 30 jobs)";

    private SetCMain() {}

    public static void main(String[] args) throws IOException {
        int code = run(args, new PrintStream(System.out, true, StandardCharsets.UTF_8), System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    static int run(String[] args, PrintStream out, PrintStream err) throws IOException {
        if (args.length == 3 && args[0].equals("dev")) {
            Path setB = Path.of(args[1]);
            Path data = Path.of(args[2]);
            List<SetAJob> jobs = new ArrayList<>(SetBLoader.load(setB, data, "dev"));
            jobs.addAll(SetBLoader.load(setB, data, "heldout"));
            out.print(renderA2(DEV, jobs));
            return 0;
        }
        if (args.length == 5 && args[0].equals("heldout")) {
            KeywordRules rules = KeywordRules.load(Path.of(args[3]));
            return SetBMain.heldOut(Path.of(args[1]), Path.of(args[2]), Path.of(args[4]),
                    jobs -> SetBMain.render(Report.SET_C, jobs, rules) + "\n" + renderA2(Report.SET_C, jobs), out, err);
        }
        err.println("usage: SetCMain dev <set-b dir> <set-b data dir>");
        err.println("   or: SetCMain heldout <set-c dir> <set-c data dir> <b2 keyword file> <new report file>");
        return 2;
    }

    private static String renderA2(String dataset, List<SetAJob> jobs) {
        List<JobOutcome> outcomes = Scorer.run(jobs, new AnalyzerV2(), 10);
        return Report.format(dataset, "A2", outcomes, true, true) + "\n"
                + GroupingCheck.format(dataset, "A2", GroupingCheck.analyze(outcomes));
    }
}
