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
import java.nio.file.Path;
import java.util.List;

/**
 * Runs B0, B1, B2 and A0 on the Set B dev split and prints the report. Only the dev split can be
 * scored here. The held-out split is run once at M5 with the frozen rules and is refused on purpose.
 */
public final class SetBMain {
    public static final String DATASET = "Set B dev";

    private SetBMain() {}

    public static void main(String[] args) throws IOException {
        int code = run(args, new PrintStream(System.out, true, StandardCharsets.UTF_8), System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    static int run(String[] args, PrintStream out, PrintStream err) throws IOException {
        if (args.length != 4) {
            err.println("usage: SetBMain <set-b dir> <data dir> <b2 keyword file> dev");
            return 2;
        }
        if (!args[3].equals("dev")) {
            err.println("only the dev split can be scored now; the held-out split is run once at M5");
            return 2;
        }
        List<SetAJob> jobs = SetBLoader.load(Path.of(args[0]), Path.of(args[1]), "dev");
        out.print(render(jobs, KeywordRules.load(Path.of(args[2]))));
        return 0;
    }

    public static String render(List<SetAJob> jobs, KeywordRules rules) {
        KeywordBaseline b2 = new KeywordBaseline(rules);
        StringBuilder sb = new StringBuilder();
        sb.append(Report.format(DATASET, "B0", Scorer.run(jobs, new AlwaysUnknownBaseline(), 0), true, false)).append('\n');
        sb.append(Report.format(DATASET, "B1", Scorer.run(jobs, new FirstErrorLineBaseline(), 1), false, true)).append('\n');
        List<JobOutcome> b2Outcomes = Scorer.run(jobs, b2, 1);
        sb.append(Report.format(DATASET, "B2", b2Outcomes, true, true)).append('\n');
        sb.append(B2Robustness.format(B2Robustness.analyze(b2, rules, jobs))).append('\n');
        sb.append(GroupingCheck.format(DATASET, "B2", GroupingCheck.analyze(b2Outcomes))).append('\n');
        List<JobOutcome> a0Outcomes = Scorer.run(jobs, new Analyzer(), 10);
        sb.append(Report.format(DATASET, "A0", a0Outcomes, true, true)).append('\n');
        sb.append(GroupingCheck.format(DATASET, "A0", GroupingCheck.analyze(a0Outcomes))).append('\n');
        List<JobOutcome> a1Outcomes = Scorer.run(jobs, new AnalyzerV1(), 10);
        sb.append(Report.format(DATASET, "A1", a1Outcomes, true, true)).append('\n');
        sb.append(GroupingCheck.format(DATASET, "A1", GroupingCheck.analyze(a1Outcomes)));
        return sb.toString();
    }
}
