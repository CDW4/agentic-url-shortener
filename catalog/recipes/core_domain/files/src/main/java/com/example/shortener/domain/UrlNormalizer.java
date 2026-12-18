package com.example.shortener.domain;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

/**
 * Validates and normalises target URLs. Only absolute http(s) URLs are accepted, which
 * blocks javascript:, data: and file: targets (XSS, local file tricks), credentials in the
 * URL (a phishing disguise) and redirect loops back to the shortener itself.
 */
public final class UrlNormalizer {

    private UrlNormalizer() {}

    public static String normalize(String raw, int maxLength, Set<String> blockedHosts) {
        String url = raw == null ? "" : raw.strip();
        if (url.isEmpty()) {
            throw new InvalidUrlException("URL must not be empty.");
        }
        if (url.length() > maxLength) {
            throw new InvalidUrlException("URL must be at most " + maxLength + " characters.");
        }
        if (url.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))) {
            throw new InvalidUrlException("URL must not contain whitespace or control characters.");
        }
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            throw new InvalidUrlException("URL is malformed.");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new InvalidUrlException("Only http and https URLs are allowed.");
        }
        if (uri.getRawUserInfo() != null) {
            throw new InvalidUrlException("URLs with embedded credentials are not allowed.");
        }
        if (uri.getHost() == null) {
            throw new InvalidUrlException("URL must include a valid host.");
        }
        int port = uri.getPort();
        if (port == 0 || port > 65535) {
            throw new InvalidUrlException("URL has an invalid port.");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (blockedHosts.stream().anyMatch(h -> h.equalsIgnoreCase(host))) {
            throw new InvalidUrlException("URL must not point back to this shortener.");
        }
        StringBuilder out = new StringBuilder(scheme).append("://").append(host);
        if (port != -1) {
            out.append(':').append(port);
        }
        if (uri.getRawPath() != null) {
            out.append(uri.getRawPath());
        }
        if (uri.getRawQuery() != null) {
            out.append('?').append(uri.getRawQuery());
        }
        if (uri.getRawFragment() != null) {
            out.append('#').append(uri.getRawFragment());
        }
        return out.toString();
    }
}
