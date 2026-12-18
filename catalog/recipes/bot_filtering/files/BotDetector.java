package com.example.shortener.service;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Recognises automated clients: link-preview unfurlers, crawlers and monitors. Chat and
 * social apps fetch every shared link to render a preview card; those fetches are not
 * human clicks (BUG-142).
 */
public final class BotDetector {

    /** Known preview agents whose user agent does not contain the word "bot". */
    private static final List<String> KNOWN_AGENTS = List.of(
            "facebookexternalhit", "facebookcatalog", "slack-imgproxy", "whatsapp", "skypeuripreview",
            "embedly", "vkshare", "pinterest", "headlesschrome", "python-requests", "curl/", "wget/");

    private static final Pattern GENERIC = Pattern.compile("bot\\b|crawler|spider|preview|monitor|uptime");

    private BotDetector() {}

    /**
     * True for automated user agents. A missing user agent is not treated as a bot: the bug
     * report is about preview fetches, and dropping unknown clients would undercount humans.
     */
    public static boolean isBot(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return false;
        }
        String ua = userAgent.toLowerCase(Locale.ROOT);
        return KNOWN_AGENTS.stream().anyMatch(ua::contains) || GENERIC.matcher(ua).find();
    }
}
