package com.example.shortener.domain;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Rules for short codes and custom aliases. */
public final class Aliases {

    private static final Pattern PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_-]{2,31}$");

    /** Paths the service owns; an alias must never shadow them. */
    static final Set<String> RESERVED =
            Set.of("api", "actuator", "v3", "swagger-ui", "docs", "health", "admin", "static", "error");

    private Aliases() {}

    public static String validate(String alias) {
        if (alias == null || !PATTERN.matcher(alias).matches()) {
            throw new InvalidAliasException(
                    "Alias must be 3-32 characters of letters, digits, '-' or '_' and start with a letter or digit.");
        }
        if (RESERVED.contains(alias.toLowerCase(Locale.ROOT))) {
            throw new InvalidAliasException("Alias '" + alias + "' is reserved.");
        }
        return alias;
    }

    /** Cheap syntax check used on the redirect hot path before touching storage. */
    public static boolean isValidCode(String code) {
        return code != null && PATTERN.matcher(code).matches();
    }
}
