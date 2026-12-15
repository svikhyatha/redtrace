package io.github.svikhyatha.redtrace.githubclient;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the rel="next" entry of an HTTP Link header. */
final class LinkHeader {

    private static final Pattern ENTRY = Pattern.compile("<([^>]*)>\\s*;\\s*rel=\"([^\"]*)\"");

    private LinkHeader() {
    }

    /**
     * Returns the next page as a path plus query only, so a request can never leave the configured host.
     * A missing or blank header means there is no next page. A header that cannot be read throws, because
     * silently stopping would lose data.
     */
    static Optional<String> nextPath(Optional<String> header) {
        if (header.isEmpty() || header.get().isBlank()) {
            return Optional.empty();
        }
        Matcher matcher = ENTRY.matcher(header.get());
        boolean sawEntry = false;
        String next = null;
        while (matcher.find()) {
            sawEntry = true;
            for (String token : matcher.group(2).trim().split("\\s+")) {
                if (token.equals("next") && next == null) {
                    next = matcher.group(1);
                }
            }
        }
        if (!sawEntry) {
            throw new IllegalStateException("Unparseable Link header");
        }
        return next == null ? Optional.empty() : Optional.of(toPathAndQuery(next));
    }

    private static String toPathAndQuery(String url) {
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Malformed next link in Link header");
        }
        String path = uri.getRawPath();
        if (path == null || !path.startsWith("/")) {
            throw new IllegalStateException("Next link in Link header has no usable path");
        }
        return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
    }
}