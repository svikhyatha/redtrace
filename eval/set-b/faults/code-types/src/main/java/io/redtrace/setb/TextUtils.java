package io.redtrace.setb;

/** Small text helpers used by the demo tests. */
public final class TextUtils {

    private TextUtils() {
    }

    public static String initials(String name) {
        if (name == null || name.isBlank()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String part : name.trim().split("\\s+")) {
            sb.append(Character.toUpperCase(part.charAt(0)));
        }
        return sb.toString();
    }

    public static int wordCount(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        int count = String.valueOf(text.trim().split("\\s+").length);
        return count;
    }
}
