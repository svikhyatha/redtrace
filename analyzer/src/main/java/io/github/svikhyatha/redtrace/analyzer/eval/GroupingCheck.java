package io.github.svikhyatha.redtrace.analyzer.eval;

import io.github.svikhyatha.redtrace.analyzer.fingerprint.Fingerprint;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Fingerprint grouping check on Set A. Cause is a proxy: repo plus gold phrase (this gives the 5
 * distinct causes of EVALUATION.md). Over all pairs of scored jobs that have a fingerprint:
 * false split = same cause, different fingerprint; false merge = different cause, same fingerprint.
 * Jobs without a gold phrase (UNKNOWN) and jobs with no fingerprint are not in any pair.
 */
public final class GroupingCheck {
    private GroupingCheck() {}

    public record Member(SetAJob job, String fingerprint) {}

    public record Result(int scoredJobs, int withFingerprint, List<List<Member>> groups,
                         int sameCausePairs, int falseSplits, int differentCausePairs, int falseMerges) {}

    public static Result analyze(List<JobOutcome> outcomes) {
        int scored = 0;
        List<Member> members = new ArrayList<>();
        for (JobOutcome o : outcomes) {
            if (o.job().phrase() == null) {
                continue;
            }
            scored++;
            Optional<String> fp = Fingerprint.of(o.result().excerpt());
            if (fp.isPresent()) {
                members.add(new Member(o.job(), fp.get()));
            }
        }
        Map<String, List<Member>> byFp = new LinkedHashMap<>();
        for (Member m : members) {
            byFp.computeIfAbsent(m.fingerprint(), k -> new ArrayList<>()).add(m);
        }
        int same = 0;
        int splits = 0;
        int diff = 0;
        int merges = 0;
        for (int i = 0; i < members.size(); i++) {
            for (int j = i + 1; j < members.size(); j++) {
                Member a = members.get(i);
                Member b = members.get(j);
                boolean sameCause = cause(a.job()).equals(cause(b.job()));
                boolean sameFp = a.fingerprint().equals(b.fingerprint());
                if (sameCause) {
                    same++;
                    if (!sameFp) {
                        splits++;
                    }
                } else {
                    diff++;
                    if (sameFp) {
                        merges++;
                    }
                }
            }
        }
        return new Result(scored, members.size(), List.copyOf(new ArrayList<>(byFp.values())), same, splits, diff, merges);
    }

    private static String cause(SetAJob j) {
        return j.repo() + "|" + j.phrase();
    }

    public static String format(Result r) {
        return format("B2", r);
    }

    public static String format(String system, Result r) {
        return format("Set A", system, r);
    }

    public static String format(String dataset, String system, Result r) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== ").append(system).append(" excerpt fingerprints on ").append(dataset)
                .append(" (").append(Report.kind(dataset)).append("; cause = repo + gold phrase, a proxy) ===\n");
        sb.append("scored jobs with a fingerprint: ").append(r.withFingerprint()).append(" of ").append(r.scoredJobs())
                .append(" (UNKNOWN jobs and jobs without evidence are excluded)\n");
        sb.append("fingerprint groups: ").append(r.groups().size()).append('\n');
        for (List<Member> g : r.groups()) {
            sb.append("  ").append(g.get(0).fingerprint(), 0, 12).append(" : ");
            for (int i = 0; i < g.size(); i++) {
                SetAJob j = g.get(i).job();
                sb.append(i == 0 ? "" : "; ").append(j.runId()).append(" / ").append(Report.cut(j.jobName(), 40));
            }
            sb.append('\n');
        }
        sb.append("same-cause pairs: ").append(r.sameCausePairs()).append(", false splits: ").append(r.falseSplits()).append('\n');
        sb.append("different-cause pairs: ").append(r.differentCausePairs()).append(", false merges: ").append(r.falseMerges()).append('\n');
        return sb.toString();
    }
}
