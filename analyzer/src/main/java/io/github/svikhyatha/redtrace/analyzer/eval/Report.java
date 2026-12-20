package io.github.svikhyatha.redtrace.analyzer.eval;

import io.github.svikhyatha.redtrace.analyzer.baseline.FailureClass;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Plain-text report for one baseline on Set A. Counts only, never an accuracy percentage. */
public final class Report {
    /** The held-out set of A1. With SET_C the only data sets that are not development sets. */
    public static final String HELD_OUT = "Set B held-out";

    /** The held-out set of A2 (D-063). */
    public static final String SET_C = "Set C held-out";

    public static final String NOT_BLIND =
            "Note: B2 is not blind. Its authors had read the Set A logs. Set A is a development set.\n";

    public static final String A0_NOTE =
            "Note: A0 draft rules are frozen at the commit that added them and were not tuned on Set A. "
                    + "The CODE_REGRESSION summary-line rule was motivated by the B2 miss on zookeeper 49492661000, "
                    + "so Set A cannot fairly test it. Set A is a development set.\n";

    private Report() {}

    public static String format(String name, List<JobOutcome> outs, boolean scoreClass, boolean scoreEvidence) {
        return format("Set A", name, outs, scoreClass, scoreEvidence);
    }

    static String kind(String dataset) {
        return dataset.equals(HELD_OUT) || dataset.equals(SET_C) ? "held-out set" : "development set";
    }

    /** Same report for another data set label, for example "Set B dev". "Set A" keeps the original notes. */
    public static String format(String dataset, String name, List<JobOutcome> outs, boolean scoreClass,
                                boolean scoreEvidence) {
        Map<String, List<JobOutcome>> runs = groupByRun(outs);
        StringBuilder sb = new StringBuilder();
        sb.append("=== ").append(name).append(" on ").append(dataset)
                .append(" (").append(kind(dataset)).append("; counts only, no accuracy claimed) ===\n");
        sb.append("jobs: ").append(outs.size()).append(", runs: ").append(runs.size()).append('\n');
        if (scoreClass) {
            classSection(sb, outs, runs);
        }
        if (scoreEvidence) {
            evidenceSection(sb, outs, runs);
        }
        if (scoreClass && scoreEvidence) {
            twoByTwo(sb, outs);
        }
        perJob(sb, outs, scoreClass, scoreEvidence);
        boolean setA = dataset.equals("Set A");
        if (name.equals("B2")) {
            sb.append(setA ? NOT_BLIND : "Note: B2 is not blind. Its keyword rules were written by the same author as these "
                    + "faults. " + dataset + " is a controlled " + kind(dataset) + ", not real-world data.\n");
        } else if (name.equals("A0")) {
            sb.append(setA ? A0_NOTE : "Note: A0 draft rules are frozen at the commit that added them and were not tuned on "
                    + dataset + ". " + dataset + " is a controlled " + kind(dataset) + " written by the author of the rules.\n");
        } else if (name.equals("A1")) {
            sb.append(setA ? "Note: A1 rules were changed after the A0 results on the Set B dev split were read (D-049). "
                    + "Set A is a development set; it is only used here to check that A1 did not get worse than A0.\n"
                    : kind(dataset).equals("held-out set")
                    ? "Note: A1 rules were changed using the Set B dev split only (D-049) and were frozen before this run. "
                    + "The author of the rules also wrote these faults, so the split was not used for tuning but is "
                    + "not unknown to the author.\n"
                    : "Note: A1 rules were changed after the A0 results on the Set B dev split were read (D-049), so "
                    + "this dev split is no longer blind to A1. No rule was taken from the held-out split.\n");
        } else if (name.equals("A2")) {
            sb.append(dataset.equals(SET_C)
                    ? "Note: A2 rules were written from A1 misses on Set B (D-064) and were frozen before this run. The author "
                    + "of the rules also wrote these faults and knew them when writing the rules.\n"
                    : "Note: A2 rules were written after reading the A1 misses on all of Set B (D-064), so these counts are "
                    + "a fit, not a result.\n");
        }
        return sb.toString();
    }

    private static Map<String, List<JobOutcome>> groupByRun(List<JobOutcome> outs) {
        Map<String, List<JobOutcome>> runs = new LinkedHashMap<>();
        for (JobOutcome o : outs) {
            runs.computeIfAbsent(o.runKey(), k -> new java.util.ArrayList<>()).add(o);
        }
        return runs;
    }

    private static void classSection(StringBuilder sb, List<JobOutcome> outs, Map<String, List<JobOutcome>> runs) {
        EnumSet<FailureClass> gold = EnumSet.noneOf(FailureClass.class);
        EnumSet<FailureClass> cols = EnumSet.noneOf(FailureClass.class);
        Map<FailureClass, Map<FailureClass, Integer>> matrix = new EnumMap<>(FailureClass.class);
        for (JobOutcome o : outs) {
            FailureClass pred = o.result().failureClass();
            if (pred == null) {
                throw new IllegalArgumentException("class scoring needs a predicted class for every job");
            }
            gold.add(o.job().label());
            cols.add(o.job().label());
            cols.add(pred);
            matrix.computeIfAbsent(o.job().label(), k -> new EnumMap<>(FailureClass.class)).merge(pred, 1, Integer::sum);
        }
        sb.append("-- class (rows: gold, columns: predicted) --\n");
        sb.append(String.format(Locale.ROOT, "%-24s", "gold \\ predicted"));
        for (FailureClass c : cols) {
            sb.append(String.format(Locale.ROOT, "%22s", c.name()));
        }
        sb.append('\n');
        for (FailureClass g : gold) {
            sb.append(String.format(Locale.ROOT, "%-24s", g.name()));
            for (FailureClass c : cols) {
                sb.append(String.format(Locale.ROOT, "%22d", matrix.get(g).getOrDefault(c, 0)));
            }
            sb.append('\n');
        }
        sb.append("per class (only classes with a true example):\n");
        for (FailureClass c : gold) {
            int goldJobs = 0;
            int hitJobs = 0;
            int predJobs = 0;
            for (JobOutcome o : outs) {
                if (o.job().label() == c) {
                    goldJobs++;
                    if (o.result().failureClass() == c) {
                        hitJobs++;
                    }
                }
                if (o.result().failureClass() == c) {
                    predJobs++;
                }
            }
            int goldRuns = 0;
            int hitRuns = 0;
            for (List<JobOutcome> run : runs.values()) {
                if (run.get(0).job().label() == c) {
                    goldRuns++;
                    if (run.stream().allMatch(o -> o.result().failureClass() == c)) {
                        hitRuns++;
                    }
                }
            }
            sb.append("  ").append(c.name()).append(": recall ").append(hitJobs).append('/').append(goldJobs)
                    .append(" jobs, ").append(hitRuns).append('/').append(goldRuns).append(" runs; precision ");
            if (predJobs == 0) {
                sb.append("n/a (never predicted)");
            } else {
                int tp = 0;
                for (JobOutcome o : outs) {
                    if (o.result().failureClass() == c && o.job().label() == c) {
                        tp++;
                    }
                }
                sb.append(tp).append('/').append(predJobs).append(" jobs");
            }
            sb.append('\n');
        }
        int okJobs = 0;
        for (JobOutcome o : outs) {
            if (o.classCorrect()) {
                okJobs++;
            }
        }
        int okRuns = 0;
        for (List<JobOutcome> run : runs.values()) {
            if (run.stream().allMatch(JobOutcome::classCorrect)) {
                okRuns++;
            }
        }
        sb.append("class correct: ").append(okJobs).append(" of ").append(outs.size()).append(" jobs, ")
                .append(okRuns).append(" of ").append(runs.size()).append(" runs (a run counts only if all its jobs are correct)\n");
    }

    private static void evidenceSection(StringBuilder sb, List<JobOutcome> outs, Map<String, List<JobOutcome>> runs) {
        int scored = 0;
        int hits = 0;
        int lines = 0;
        for (JobOutcome o : outs) {
            if (o.evidenceHit() != null) {
                scored++;
                lines += o.result().excerpt().size();
                if (o.evidenceHit()) {
                    hits++;
                }
            }
        }
        int runsScored = 0;
        int runsHit = 0;
        for (List<JobOutcome> run : runs.values()) {
            List<JobOutcome> s = run.stream().filter(o -> o.evidenceHit() != null).toList();
            if (!s.isEmpty()) {
                runsScored++;
                if (s.stream().allMatch(JobOutcome::evidenceHit)) {
                    runsHit++;
                }
            }
        }
        sb.append("-- evidence-hit (jobs without a gold phrase are excluded) --\n");
        sb.append("hit: ").append(hits).append(" of ").append(scored).append(" jobs, ")
                .append(runsHit).append(" of ").append(runsScored).append(" runs\n");
        double mean = scored == 0 ? 0.0 : (double) lines / scored;
        sb.append("mean excerpt length: ").append(String.format(Locale.ROOT, "%.2f", mean)).append(" lines\n");
    }

    private static void twoByTwo(StringBuilder sb, List<JobOutcome> outs) {
        int[] jobs = new int[4];
        int[] runs = new int[4];
        int mixed = 0;
        Map<String, Set<Integer>> cellsByRun = new LinkedHashMap<>();
        for (JobOutcome o : outs) {
            if (o.evidenceHit() == null) {
                continue;
            }
            int cell = (o.classCorrect() ? 0 : 2) + (o.evidenceHit() ? 0 : 1);
            jobs[cell]++;
            cellsByRun.computeIfAbsent(o.runKey(), k -> new LinkedHashSet<>()).add(cell);
        }
        for (Set<Integer> cells : cellsByRun.values()) {
            if (cells.size() == 1) {
                runs[cells.iterator().next()]++;
            } else {
                mixed++;
            }
        }
        sb.append("-- right for the right reason (jobs with a gold phrase) --\n");
        String[] names = {"class correct, evidence hit (right for the right reason)",
            "class correct, evidence miss (accidental)", "class wrong, evidence hit", "class wrong, evidence miss"};
        for (int i = 0; i < 4; i++) {
            sb.append(names[i]).append(": jobs ").append(jobs[i]).append(", runs ").append(runs[i]).append('\n');
        }
        sb.append("runs with mixed cells: ").append(mixed).append('\n');
    }

    private static void perJob(StringBuilder sb, List<JobOutcome> outs, boolean cls, boolean evid) {
        sb.append("-- per job (console only; excerpts are third-party log text) --\n");
        for (JobOutcome o : outs) {
            sb.append(o.job().runId()).append(" | ").append(cut(o.job().jobName(), 40))
                    .append(" | gold ").append(o.job().label());
            if (cls) {
                sb.append(" | predicted ").append(o.result().failureClass());
            }
            if (evid) {
                sb.append(" | evidence ").append(o.evidenceHit() == null ? "n/a" : o.evidenceHit() ? "hit" : "miss");
                sb.append(" | excerpt: ").append(o.result().excerpt().isEmpty() ? "-" : cut(o.result().excerpt().get(0), 120));
            }
            sb.append('\n');
        }
    }

    static String cut(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
