package io.github.svikhyatha.redtrace.github;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.svikhyatha.redtrace.analyses.AnalysisService;
import io.github.svikhyatha.redtrace.analyses.FakeAnalysisStore;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class JobWorkerTest {
    private static final WorkflowJobEvent JOB = GitHubJobProcessorTest.JOB;
    private final FakeAnalysisStore store = new FakeAnalysisStore();
    private final FakeGitHub github = new FakeGitHub();
    private final FakeJobQueue queue = new FakeJobQueue();
    private final GitHubJobProcessor processor = new GitHubJobProcessor(github, new AnalysisService(store), store, new FakeJobRunStore(), new FakeFlakyStore());
    private final GitHubAppClientTest.MovableClock clock = new GitHubAppClientTest.MovableClock();
    private final JobWorker worker = new JobWorker(new GitHubAppProperties("1", "k", "s", null), queue, processor, clock);

    @Test
    void allDueJobsAreProcessedAndMarkedDone() {
        queue.enqueue(JOB);
        queue.enqueue(new WorkflowJobEvent(77, "octo-org/example", 9002, 5005, GitHubJobProcessorTest.SHA));
        worker.poll();
        assertEquals(List.of("done 9001", "done 9002"), queue.log);
        assertEquals(2, store.saved.size());
    }

    @Test
    void aFailedTryIsRepeatedLaterWithTheSafeMessage() {
        github.failOnLog = new GitHubException("job log: GitHub answered 503");
        queue.enqueue(JOB);
        worker.poll();
        assertEquals(List.of("retry 9001 in 30s: job log: GitHub answered 503"), queue.log);
        assertTrue(store.saved.isEmpty());
    }

    @Test
    void theFifthFailedTryGivesUp() {
        github.failOnLog = new GitHubException("job log: GitHub answered 404");
        worker.runOne(new QueuedJob(9001, 5, JOB));
        assertEquals(List.of("fail 9001: job log: GitHub answered 404"), queue.log);
    }

    @Test
    void aJobWhoseLastTryNeverFinishedIsNotTriedASixthTime() {
        worker.runOne(new QueuedJob(9001, 6, JOB));
        assertEquals(List.of("fail 9001: gave up: the last try did not finish"), queue.log);
        assertTrue(github.calls.isEmpty());
    }

    @Test
    void otherErrorsShowOnlyTheirTypeBecauseTheMessageCouldHoldLogText() {
        github.failOnLog = new IllegalStateException("secret line from a log");
        worker.runOne(new QueuedJob(9001, 1, JOB));
        assertEquals(List.of("retry 9001 in 30s: IllegalStateException"), queue.log);
    }

    @Test
    void theDatabaseIsAskedOnlyWhenWokenWhenAJobIsDueOrAfter15Minutes() {
        Instant start = clock.now;
        worker.poll();
        assertEquals(1, queue.claims, "the first poll looks");
        worker.poll();
        assertEquals(1, queue.claims, "nothing due, not woken: no query");

        worker.wakeUp();
        worker.poll();
        assertEquals(2, queue.claims);

        queue.nextDue = start.plusSeconds(30);
        worker.wakeUp();
        worker.poll();
        clock.now = start.plusSeconds(29);
        worker.poll();
        assertEquals(3, queue.claims);
        clock.now = start.plusSeconds(30);
        queue.nextDue = null;
        worker.poll();
        assertEquals(4, queue.claims, "a retry that is due is looked for");

        clock.now = start.plusSeconds(30).plus(JobWorker.IDLE_CHECK).minusSeconds(1);
        worker.poll();
        assertEquals(4, queue.claims);
        clock.now = clock.now.plusSeconds(1);
        worker.poll();
        assertEquals(5, queue.claims, "the 15-minute safety check");
    }

    @Test
    void waitsDoubleFrom30Seconds() {
        assertEquals(Duration.ofSeconds(30), JobWorker.delay(1));
        assertEquals(Duration.ofSeconds(60), JobWorker.delay(2));
        assertEquals(Duration.ofSeconds(120), JobWorker.delay(3));
        assertEquals(Duration.ofSeconds(240), JobWorker.delay(4));
    }

    @Test
    void withoutTheAppSettingsTheQueueIsNotAsked() {
        JobQueue refusing = new FakeJobQueue() {
            @Override
            public java.util.Optional<QueuedJob> claim() {
                throw new AssertionError("must not be called");
            }
        };
        new JobWorker(new GitHubAppProperties(null, null, null, null), refusing, processor, clock).poll();
    }
}
