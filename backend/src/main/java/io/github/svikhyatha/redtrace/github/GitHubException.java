package io.github.svikhyatha.redtrace.github;

/** A GitHub call failed. The message never contains a token, a key or a log. */
class GitHubException extends RuntimeException {
    GitHubException(String message) {
        super(message);
    }

    GitHubException(String message, Throwable cause) {
        super(message, cause);
    }
}
