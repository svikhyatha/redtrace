package io.github.svikhyatha.redtrace.githubclient;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Optional;

/**
 * Decides whether a log download location (a temporary signed URL) may be fetched. The reason text never
 * contains the URL. Not covered: a public host name that resolves to a private address (no DNS checks).
 */
public final class LogLocationPolicy {

    private final boolean allowLoopback;

    private LogLocationPolicy(boolean allowLoopback) {
        this.allowLoopback = allowLoopback;
    }

    /** Production policy: https only, no user info, no local or private hosts. */
    public static LogLocationPolicy strict() {
        return new LogLocationPolicy(false);
    }

    /** Tests only: additionally allows http and https to loopback hosts. */
    public static LogLocationPolicy allowLoopbackForTests() {
        return new LogLocationPolicy(true);
    }

    /** Empty when the location is acceptable, otherwise a short generic reason. */
    public Optional<String> violation(URI uri) {
        if (uri == null || !uri.isAbsolute() || uri.getHost() == null) {
            return Optional.of("not an absolute URL with a host");
        }
        if (uri.getRawUserInfo() != null) {
            return Optional.of("contains user info");
        }
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost();
        if (allowLoopback && isLoopbackHost(host) && (scheme.equals("http") || scheme.equals("https"))) {
            return Optional.empty();
        }
        if (!scheme.equals("https")) {
            return Optional.of("scheme is not https");
        }
        if (isForbiddenHost(host)) {
            return Optional.of("host is local or private");
        }
        return Optional.empty();
    }

    private static boolean isLoopbackHost(String rawHost) {
        String host = stripBrackets(rawHost).toLowerCase(Locale.ROOT);
        if (host.equals("localhost")) {
            return true;
        }
        if (looksLikeIpLiteral(host)) {
            try {
                return InetAddress.getByName(host).isLoopbackAddress();
            } catch (UnknownHostException e) {
                return false;
            }
        }
        return false;
    }

    private static boolean isForbiddenHost(String rawHost) {
        String host = stripBrackets(rawHost).toLowerCase(Locale.ROOT);
        if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal")) {
            return true;
        }
        if (looksLikeIpLiteral(host)) {
            try {
                return isNonPublic(InetAddress.getByName(host));
            } catch (UnknownHostException e) {
                return true;
            }
        }
        return false;
    }

    private static boolean isNonPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 16 && (bytes[0] & 0xfe) == 0xfc) {
            return true;
        }
        return bytes.length == 4 && (bytes[0] & 0xff) == 100 && (bytes[1] & 0xc0) == 64;
    }

    private static boolean looksLikeIpLiteral(String host) {
        return host.indexOf(':') >= 0 || host.matches("\\d{1,3}(\\.\\d{1,3}){3}");
    }

    private static String stripBrackets(String host) {
        if (host.startsWith("[") && host.endsWith("]")) {
            return host.substring(1, host.length() - 1);
        }
        return host;
    }
}