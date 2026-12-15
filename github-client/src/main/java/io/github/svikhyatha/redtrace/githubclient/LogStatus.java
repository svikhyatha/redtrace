package io.github.svikhyatha.redtrace.githubclient;

/** Outcome of a log download. FAILED means "try again later"; the others describe the log itself. */
public enum LogStatus {
    /** Downloaded and stored in this call. */
    STORED,
    /** The target file already existed; nothing was requested. */
    ALREADY_STORED,
    /** HTTP 410 from the log endpoint. */
    EXPIRED,
    /** HTTP 404 from the log endpoint. */
    NOT_FOUND,
    /** Larger than the byte cap; nothing was stored. */
    TOO_LARGE,
    /** Cannot be fetched with this link (rejected location, unexpected response, storage 404/410). */
    UNAVAILABLE,
    /** Gave up after retries because of temporary problems. Do not record as a property of the log. */
    FAILED
}