package io.github.svikhyatha.redtrace.githubclient;

import java.time.Duration;

/** Pauses the current thread. Injected so tests never really sleep. */
@FunctionalInterface
public interface Sleeper {

    void sleep(Duration duration) throws InterruptedException;

    Sleeper SYSTEM = duration -> Thread.sleep(duration);
}