package io.github.svikhyatha.redtrace.githubclient;

import java.net.URI;

/** Renders a URI without its query, fragment or user info, so it is safe to log. */
final class SafeUris {

    private SafeUris() {
    }

    static String describe(URI uri) {
        StringBuilder text = new StringBuilder();
        text.append(uri.getScheme()).append("://").append(uri.getHost());
        if (uri.getPort() != -1) {
            text.append(':').append(uri.getPort());
        }
        if (uri.getRawPath() != null) {
            text.append(uri.getRawPath());
        }
        return text.toString();
    }
}