package io.github.svikhyatha.redtrace.github;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Keeps jobs in memory. Every queued job is due at once; delays are only recorded. */
class FakeJobQueue implements JobQueue {
    final Map<Long, String> status = new LinkedHashMap<>();
    final Map<Long, Integer> attempts = new LinkedHashMap<>();
    final Map<Long, WorkflowJobEvent> events = new LinkedHashMap<>();
    final List<String> log = new ArrayList<>();
    Instant nextDue;
    int claims;

    @Override
    public boolean enqueue(WorkflowJobEvent e) {
        if (events.containsKey(e.jobId())) {
            return false;
        }
        events.put(e.jobId(), e);
        status.put(e.jobId(), "queued");
        attempts.put(e.jobId(), 0);
        return true;
    }

    @Override
    public Optional<QueuedJob> claim() {
        claims++;
        return status.entrySet().stream().filter(s -> s.getValue().equals("queued")).findFirst().map(s -> {
            long id = s.getKey();
            status.put(id, "running");
            attempts.merge(id, 1, Integer::sum);
            return new QueuedJob(id, attempts.get(id), events.get(id));
        });
    }

    @Override
    public void done(long id) {
        status.put(id, "done");
        log.add("done " + id);
    }

    @Override
    public void retryLater(long id, Duration delay, String error) {
        status.put(id, "queued-later");
        log.add("retry " + id + " in " + delay.toSeconds() + "s: " + error);
    }

    @Override
    public Optional<Instant> nextDue() {
        return Optional.ofNullable(nextDue);
    }

    @Override
    public void fail(long id, String error) {
        status.put(id, "failed");
        log.add("fail " + id + ": " + error);
    }
}
