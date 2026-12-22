package io.github.svikhyatha.redtrace.github;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** The queue of failed jobs between the webhook and the worker. An interface so that unit tests need no database. */
interface JobQueue {
    /** Adds the job. False if this GitHub job is already in the queue, in any state. */
    boolean enqueue(WorkflowJobEvent event);

    /**
     * Takes the next job that is due and marks it running for a while. A running job whose time ran out (the
     * worker stopped) is due again. Empty if no job is due. Two workers never get the same job.
     */
    Optional<QueuedJob> claim();

    void done(long id);

    /** Puts the job back, to be tried again after the delay. */
    void retryLater(long id, Duration delay, String error);

    /** Gives up on the job. */
    void fail(long id, String error);

    /** When the next job becomes due: the earliest retry time, or the end of a running job's reservation. */
    Optional<Instant> nextDue();
}
