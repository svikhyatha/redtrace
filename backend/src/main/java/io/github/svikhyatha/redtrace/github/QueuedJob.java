package io.github.svikhyatha.redtrace.github;

/** A job taken from the queue. attempts counts this try. */
record QueuedJob(long id, int attempts, WorkflowJobEvent event) {
}
