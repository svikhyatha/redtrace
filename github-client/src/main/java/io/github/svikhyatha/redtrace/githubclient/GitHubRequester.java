package io.github.svikhyatha.redtrace.githubclient;

/** Anything that can perform a GitHub GET: the plain client, a retrying wrapper, or a test fake. */
@FunctionalInterface
public interface GitHubRequester {

    GitHubResponse get(String pathAndQuery);
}