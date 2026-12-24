package io.github.svikhyatha.redtrace.github;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Keeps job runs in memory, like job_runs. */
class FakeJobRunStore implements JobRunStore {
    final Map<Long, FinishedJob> jobs = new LinkedHashMap<>();
    final Map<Long, List<String>> tests = new LinkedHashMap<>();

    @Override
    public boolean record(FinishedJob job) {
        if (jobs.containsKey(job.jobId())) {
            return false;
        }
        jobs.put(job.jobId(), job);
        tests.put(job.jobId(), job.failed() ? null : List.of());
        return true;
    }

    @Override
    public boolean needsFailedTests(long jobId) {
        return jobs.containsKey(jobId) && jobs.get(jobId).failed() && tests.get(jobId) == null;
    }

    @Override
    public void setFailedTests(long jobId, List<String> names) {
        if (jobs.containsKey(jobId)) {
            tests.put(jobId, List.copyOf(names));
        }
    }

    @Override
    public java.util.Optional<JobRun> find(long jobId) {
        return recent(null).stream().filter(r -> r.jobId() == jobId).findFirst();
    }

    @Override
    public List<String> failedTests(long jobId) {
        List<String> t = tests.get(jobId);
        return t == null ? List.of() : t;
    }

    @Override
    public boolean hadFailedAttempt(FinishedJob p) {
        return jobs.values().stream().anyMatch(j -> j.failed() && j.repo().equals(p.repo()) && j.runId() == p.runId()
                && j.workflowName().equals(p.workflowName()) && j.jobName().equals(p.jobName())
                && j.runAttempt() < p.runAttempt());
    }

    @Override
    public List<JobRun> recent(String repo) {
        List<JobRun> out = new ArrayList<>();
        for (FinishedJob j : jobs.values()) {
            if (repo == null || repo.equals(j.repo())) {
                out.addFirst(new JobRun(j.jobId(), j.repo(), j.runId(), j.runAttempt(), j.workflowName(), j.jobName(),
                        j.headSha(), j.failed() ? "failure" : "success", tests.get(j.jobId()), Instant.EPOCH));
            }
        }
        return out;
    }
}
