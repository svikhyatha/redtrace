package io.github.svikhyatha.redtrace.analyzer.eval;

import io.github.svikhyatha.redtrace.analyzer.baseline.Baseline;
import io.github.svikhyatha.redtrace.analyzer.baseline.BaselineResult;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Runs one baseline over Set A jobs. The excerpt cap is enforced (never truncated), and every
 * excerpt line must be a line of the job's cleaned log. Excerpts are not cleaned again.
 * Evidence-hit: some excerpt line contains the job's gold phrase as an exact substring (per line).
 */
public final class Scorer {
    private Scorer() {}

    public static List<JobOutcome> run(List<SetAJob> jobs, Baseline baseline, int lineCap) {
        Objects.requireNonNull(jobs, "jobs");
        Objects.requireNonNull(baseline, "baseline");
        checkRunsShareLabel(jobs);
        java.util.ArrayList<JobOutcome> out = new java.util.ArrayList<>();
        for (SetAJob job : jobs) {
            String where = job.runId() + " / " + job.jobName();
            BaselineResult r = baseline.analyze(job.cleanedLines());
            if (r.excerpt().size() > lineCap) {
                throw new IllegalArgumentException(baseline.name() + " returned " + r.excerpt().size()
                        + " lines, cap is " + lineCap + ": " + where);
            }
            for (String line : r.excerpt()) {
                if (!job.cleanedLines().contains(line)) {
                    throw new IllegalArgumentException(baseline.name()
                            + " returned a line that is not in the cleaned log: " + where);
                }
            }
            Boolean classCorrect = r.failureClass() == null ? null : r.failureClass() == job.label();
            Boolean evidenceHit = null;
            if (job.phrase() != null) {
                boolean hit = false;
                for (String line : r.excerpt()) {
                    if (line.contains(job.phrase())) {
                        hit = true;
                    }
                }
                evidenceHit = hit;
            }
            out.add(new JobOutcome(job, r, classCorrect, evidenceHit));
        }
        return List.copyOf(out);
    }

    private static void checkRunsShareLabel(List<SetAJob> jobs) {
        Map<String, SetAJob> first = new HashMap<>();
        for (SetAJob j : jobs) {
            SetAJob f = first.putIfAbsent(j.repo() + "/" + j.runId(), j);
            if (f != null && f.label() != j.label()) {
                throw new IllegalArgumentException("jobs of one run have different labels: " + j.runId());
            }
        }
    }
}
