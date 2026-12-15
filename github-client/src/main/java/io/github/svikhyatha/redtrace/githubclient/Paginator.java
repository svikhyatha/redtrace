package io.github.svikhyatha.redtrace.githubclient;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Follows rel="next" links and returns every page. It never truncates silently: more pages than
 * maxPages, or a repeated next link, throws IllegalStateException.
 */
public final class Paginator {

    private final GitHubRequester requester;

    public Paginator(GitHubRequester requester) {
        this.requester = Objects.requireNonNull(requester, "requester");
    }

    public List<GitHubResponse> getAll(String firstPath, int maxPages) {
        if (maxPages < 1) {
            throw new IllegalArgumentException("maxPages must be at least 1");
        }
        List<GitHubResponse> pages = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        String path = firstPath;
        visited.add(path);
        while (true) {
            GitHubResponse response = requester.get(path);
            pages.add(response);
            Optional<String> next = LinkHeader.nextPath(response.link());
            if (next.isEmpty()) {
                return List.copyOf(pages);
            }
            if (pages.size() >= maxPages) {
                throw new IllegalStateException(
                        "More than " + maxPages + " pages available; refusing to truncate silently");
            }
            if (!visited.add(next.get())) {
                throw new IllegalStateException("Pagination loop detected");
            }
            path = next.get();
        }
    }
}