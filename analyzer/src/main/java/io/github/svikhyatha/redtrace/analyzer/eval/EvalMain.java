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

/** Runs B0, B1 and B2 on Set A and prints the report to the console. Nothing is written to files. */
public final class EvalMain {
    private EvalMain() {}

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("usage: EvalMain <set-a dir> <fixtures dir> <b2 keyword file>");
            System.exit(2);
            return;
        }
        List<SetAJob> jobs = SetALoader.load(Path.of(args[0]), Path.of(args[1]));
        KeywordRules rules = KeywordRules.load(Path.of(args[2]));
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        out.print(render(jobs, rules));
    }

    /** The whole text report: B0, B1, B2, the B2 robustness section, the fingerprint checks and A0. */
    public static String render(List<SetAJob> jobs, KeywordRules rules) {
        KeywordBaseline b2 = new KeywordBaseline(rules);
        StringBuilder sb = new StringBuilder();
        sb.append(Report.format("B0", Scorer.run(jobs, new AlwaysUnknownBaseline(), 0), true, false)).append('\n');
        sb.append(Report.format("B1", Scorer.run(jobs, new FirstErrorLineBaseline(), 1), false, true)).append('\n');
        List<JobOutcome> b2Outcomes = Scorer.run(jobs, b2, 1);
        sb.append(Report.format("B2", b2Outcomes, true, true)).append('\n');
        sb.append(B2Robustness.format(B2Robustness.analyze(b2, rules, jobs))).append('\n');
        sb.append(GroupingCheck.format(GroupingCheck.analyze(b2Outcomes))).append('\n');
        List<JobOutcome> a0Outcomes = Scorer.run(jobs, new Analyzer(), 10);
        sb.append(Report.format("A0", a0Outcomes, true, true)).append('\n');
        sb.append(GroupingCheck.format("A0", GroupingCheck.analyze(a0Outcomes))).append('\n');
        List<JobOutcome> a1Outcomes = Scorer.run(jobs, new AnalyzerV1(), 10);
        sb.append(Report.format("A1", a1Outcomes, true, true)).append('\n');
        sb.append(GroupingCheck.format("A1", GroupingCheck.analyze(a1Outcomes)));
        return sb.toString();
    }
}
