package io.github.svikhyatha.redtrace.githubclient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PaginatorTest {

    private final List<String> requested = new ArrayList<>();

    private static GitHubResponse page(String nextPath) {
        Optional<String> link = nextPath == null
                ? Optional.empty()
                : Optional.of("<https://api.github.com" + nextPath + ">; rel=\"next\"");
        return new GitHubResponse(200, "[]", Optional.empty(), link, Optional.empty());
    }

    private GitHubRequester requester(Map<String, GitHubResponse> pages) {
        return path -> {
            requested.add(path);
            GitHubResponse response = pages.get(path);
            if (response == null) {
                throw new AssertionError("unexpected path " + path);
            }
            return response;
        };
    }

    private static Map<String, GitHubResponse> threePages() {
        return Map.of(
                "/items?page=1", page("/items?page=2"),
                "/items?page=2", page("/items?page=3"),
                "/items?page=3", page(null));
    }

    @Test
    void followsNextLinksInOrder() {
        List<GitHubResponse> pages = new Paginator(requester(threePages())).getAll("/items?page=1", 10);
        assertEquals(3, pages.size());
        assertEquals(List.of("/items?page=1", "/items?page=2", "/items?page=3"), requested);
    }

    @Test
    void singlePageIsReturnedAsIs() {
        List<GitHubResponse> pages =
                new Paginator(requester(Map.of("/items", page(null)))).getAll("/items", 10);
        assertEquals(1, pages.size());
        assertEquals(List.of("/items"), requested);
    }

    @Test
    void morePagesThanTheLimitFailsInsteadOfTruncating() {
        Paginator paginator = new Paginator(requester(threePages()));
        assertThrows(IllegalStateException.class, () -> paginator.getAll("/items?page=1", 2));
        assertEquals(List.of("/items?page=1", "/items?page=2"), requested);
    }

    @Test
    void repeatedNextLinkIsDetectedAsALoop() {
        Map<String, GitHubResponse> pages = Map.of(
                "/items?page=1", page("/items?page=2"),
                "/items?page=2", page("/items?page=1"));
        IllegalStateException error = assertThrows(
                IllegalStateException.class, () -> new Paginator(requester(pages)).getAll("/items?page=1", 10));
        assertTrue(error.getMessage().contains("loop"));
        assertEquals(List.of("/items?page=1", "/items?page=2"), requested);
    }

    @Test
    void errorOnALaterPagePropagatesWithoutAPartialResult() {
        GitHubRequester failing = path -> {
            if (path.equals("/items?page=1")) {
                return page("/items?page=2");
            }
            throw new GitHubApiException.Transient("HTTP 502 from test", 502);
        };
        assertThrows(GitHubApiException.Transient.class, () -> new Paginator(failing).getAll("/items?page=1", 10));
    }

    @Test
    void maxPagesMustBePositive() {
        Paginator paginator = new Paginator(requester(Map.of()));
        assertThrows(IllegalArgumentException.class, () -> paginator.getAll("/items", 0));
    }
}