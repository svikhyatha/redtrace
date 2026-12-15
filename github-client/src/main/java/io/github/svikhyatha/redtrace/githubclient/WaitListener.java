package io.github.svikhyatha.redtrace.githubclient;

/**
 * Told before the client pauses. If a listener throws, the exception propagates and the request fails;
 * it is never swallowed.
 */
@FunctionalInterface
public interface WaitListener {

    void onWait(WaitEvent event);

    WaitListener NONE = event -> { };
}