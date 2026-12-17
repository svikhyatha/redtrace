package io.github.svikhyatha.redtrace.analyzer.eval;

import io.github.svikhyatha.redtrace.analyzer.baseline.BaselineResult;

/**
 * One baseline result on one Set A job.
 *
 * @param classCorrect null when the baseline gave no class (B1)
 * @param evidenceHit null when the job has no gold phrase (excluded from evidence-hit)
 */
public record JobOutcome(SetAJob job, BaselineResult result, Boolean classCorrect, Boolean evidenceHit) {
    public String runKey() {
        return job.repo() + "/" + job.runId();
    }
}
