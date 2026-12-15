package io.github.svikhyatha.redtrace.githubclient;

import java.time.Duration;
import java.util.Objects;

/**
 * Describes a pause before a retry or a proactive throttle. The path never contains a query string
 * or fragment, so an event is safe to print.
 */
public record WaitEvent(Reason reason, int attempt, Duration delay, String path) {

    public enum Reason {
        RETRY_TRANSIENT,
        RETRY_RATE_LIMITED,
        THROTTLE
    }

    public WaitEvent {
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(delay, "delay");
        Objects.requireNonNull(path, "path");
        path = stripQueryAndFragment(path);
    }

    private static String stripQueryAndFragment(String value) {
        int cut = value.length();
        int query = value.indexOf('?');
        int fragment = value.indexOf('#');
        if (query >= 0) {
            cut = Math.min(cut, query);
        }
        if (fragment >= 0) {
            cut = Math.min(cut, fragment);
        }
        return value.substring(0, cut);
    }
}