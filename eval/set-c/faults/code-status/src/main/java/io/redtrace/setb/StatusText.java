package io.redtrace.setb;

/** Text for a few HTTP status codes. */
public final class StatusText {

    private StatusText() {
    }

    public static String of(int code) {
        if (code >= 500) {
            return "503 Service Unavailable";
        }
        return code + " OK";
    }
}
