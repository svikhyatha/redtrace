package io.github.svikhyatha.redtrace;

/**
 * Checks REDTRACE_DB_URL before Spring starts, so a wrong value gives a plain message instead of "Failed to
 * determine a suitable driver class". The message never contains a password: it shows at most the part before
 * "://", where no password can be.
 */
final class DbUrlCheck {
    static final String PREFIX = "jdbc:postgresql://";

    private DbUrlCheck() {
    }

    /** Null if the value is fine or not set (then the local default is used); otherwise what is wrong. */
    static String problem(String url) {
        if (url == null) {
            return null;
        }
        if (url.isBlank()) {
            return "REDTRACE_DB_URL is set but empty.";
        }
        if (!url.equals(url.strip())) {
            return "REDTRACE_DB_URL has a space or line break at its start or end.";
        }
        if (url.startsWith("\"") || url.startsWith("'")) {
            return "REDTRACE_DB_URL starts with a quote mark; remove the quotes.";
        }
        if (!url.startsWith(PREFIX)) {
            int scheme = url.indexOf("://");
            String start = scheme >= 0 && scheme <= 20 ? url.substring(0, scheme + 3) : "(not shown)";
            return "REDTRACE_DB_URL must start with " + PREFIX + " but starts with " + start + ".";
        }
        if (url.indexOf('@') >= 0) {
            return "REDTRACE_DB_URL must not contain a user or password (it has '@'); "
                    + "put them in REDTRACE_DB_USER and REDTRACE_DB_PASSWORD.";
        }
        return null;
    }
}
