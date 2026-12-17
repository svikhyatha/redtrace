package io.github.svikhyatha.redtrace.analyzer.eval;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import io.github.svikhyatha.redtrace.analyzer.baseline.KeywordBaseline;
import io.github.svikhyatha.redtrace.analyzer.baseline.KeywordBaseline.ClassMatch;
import io.github.svikhyatha.redtrace.analyzer.baseline.KeywordRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Robustness report for B2: competing class matches per job and the share of all priority orders
 * that give the correct class. The official B2 result always uses the fixed order. This report
 * never selects or prints a best order.
 */
public final class B2Robustness {
    private B2Robustness() {}

    public record Detail(SetAJob job, Map<FailureClass, ClassMatch> matches, FailureClass official,
                         boolean unambiguous, int correctOrders, int totalOrders) {}

    public static List<Detail> analyze(KeywordBaseline b2, KeywordRules rules, List<SetAJob> jobs) {
        List<List<FailureClass>> orders = permutations(rules.priority());
        List<Detail> out = new ArrayList<>();
        for (SetAJob job : jobs) {
            Map<FailureClass, ClassMatch> matches = b2.allMatches(job.cleanedLines());
            FailureClass official = b2.analyze(job.cleanedLines()).failureClass();
            int correct = 0;
            for (List<FailureClass> order : orders) {
                FailureClass chosen = FailureClass.UNKNOWN;
                for (FailureClass c : order) {
                    if (matches.containsKey(c)) {
                        chosen = c;
                        break;
                    }
                }
                if (chosen == job.label()) {
                    correct++;
                }
            }
            out.add(new Detail(job, matches, official, matches.size() == 1, correct, orders.size()));
        }
        return List.copyOf(out);
    }

    public static String format(List<Detail> details) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== B2 competing matches and priority robustness (robustness report only; the official B2 result uses the fixed order) ===\n");
        int all = 0;
        int none = 0;
        int some = 0;
        for (Detail d : details) {
            sb.append(d.job().runId()).append(" | ").append(Report.cut(d.job().jobName(), 40))
                    .append(" | gold ").append(d.job().label())
                    .append(" | official ").append(d.official())
                    .append(" | unambiguous ").append(d.unambiguous() ? "yes" : "no")
                    .append(" | correct in ").append(d.correctOrders()).append(" of ").append(d.totalOrders())
                    .append(" orders\n");
            for (Map.Entry<FailureClass, ClassMatch> e : d.matches().entrySet()) {
                sb.append("    matched ").append(e.getKey()).append(" (").append(e.getValue().lines())
                        .append(" lines), first: ").append(Report.cut(e.getValue().firstLine(), 120)).append('\n');
            }
            if (d.correctOrders() == d.totalOrders()) {
                all++;
            } else if (d.correctOrders() == 0) {
                none++;
            } else {
                some++;
            }
        }
        sb.append("jobs correct in all orders: ").append(all).append(", in no order: ").append(none)
                .append(", in some orders: ").append(some).append('\n');
        return sb.toString();
    }

    /** All orderings of the input, in a fixed order; the first one is the input order. */
    static <T> List<List<T>> permutations(List<T> items) {
        List<List<T>> out = new ArrayList<>();
        permute(new ArrayList<>(items), 0, out);
        return out;
    }

    private static <T> void permute(List<T> a, int k, List<List<T>> out) {
        if (k == a.size()) {
            out.add(List.copyOf(a));
            return;
        }
        for (int i = k; i < a.size(); i++) {
            java.util.Collections.swap(a, k, i);
            permute(a, k + 1, out);
            java.util.Collections.swap(a, k, i);
        }
    }
}
