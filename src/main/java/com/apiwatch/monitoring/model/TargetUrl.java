package com.apiwatch.monitoring.model;

import java.net.URI;

/** Basic input validation for a local CLI; not an SSRF security boundary. */
public final class TargetUrl {
    private TargetUrl() { }

    public static URI parse(String input) {
        URI uri;
        try {
            uri = URI.create(input);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Malformed URL.");
        }
        validate(uri);
        return uri;
    }

    public static void validate(URI uri) {
        if (uri == null || !("http".equalsIgnoreCase(uri.getScheme())
                || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException("Only HTTP and HTTPS URLs are supported.");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new IllegalArgumentException("URL must contain a valid host.");
        }
        if (uri.getRawUserInfo() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("Embedded credentials and URL fragments are not allowed.");
        }
        int port = uri.getPort();
        if (port == 0 || port > 65535) {
            throw new IllegalArgumentException("Port must be between 1 and 65535.");
        }
    }
}
