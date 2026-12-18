package com.example.shortener.service;

import com.example.shortener.config.ShortenerProperties;
import com.example.shortener.domain.AliasUnavailableException;
import com.example.shortener.domain.Aliases;
import com.example.shortener.domain.CodeGenerator;
import com.example.shortener.domain.CodeSpaceExhaustedException;
import com.example.shortener.domain.LinkNotFoundException;
import com.example.shortener.domain.UrlNormalizer;
import com.example.shortener.persistence.ClickEntity;
import com.example.shortener.persistence.ClickRepository;
import com.example.shortener.persistence.LinkEntity;
import com.example.shortener.persistence.LinkRepository;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The use cases of the shortener, independent of HTTP. */
@Service
public class LinkService {

    private static final Logger log = LoggerFactory.getLogger(LinkService.class);
    private static final int MAX_HEADER_LENGTH = 512;

    private final LinkRepository links;
    private final ClickRepository clicks;
    private final ShortenerProperties properties;
    private final Clock clock;
    private final CodeGenerator codes;
    private final VisitorHasher visitorHasher;
    private final LinkCache cache;
    private final Set<String> blockedHosts;

    public LinkService(
            LinkRepository links,
            ClickRepository clicks,
            ShortenerProperties properties,
            Clock clock,
            CodeGenerator codes,
            VisitorHasher visitorHasher,
            LinkCache cache) {
        this.links = links;
        this.clicks = clicks;
        this.properties = properties;
        this.clock = clock;
        this.codes = codes;
        this.visitorHasher = visitorHasher;
        this.cache = cache;
        String ownHost = URI.create(properties.baseUrl()).getHost();
        this.blockedHosts = ownHost == null ? Set.of() : Set.of(ownHost);
    }

    public Link shorten(String rawUrl, String customAlias) {
        String url = UrlNormalizer.normalize(rawUrl, properties.maxUrlLength(), blockedHosts);
        Instant now = clock.instant();
        if (customAlias != null) {
            String alias = Aliases.validate(customAlias);
            try {
                return Link.from(links.saveAndFlush(new LinkEntity(alias, url, true, now)));
            } catch (DataIntegrityViolationException e) {
                throw new AliasUnavailableException("Alias '" + alias + "' is already in use.");
            }
        }
        // Bounded retry: collisions are rare but the loop must always terminate.
        for (int attempt = 1; attempt <= properties.maxCodeAttempts(); attempt++) {
            String code = codes.next(properties.codeLength());
            try {
                return Link.from(links.saveAndFlush(new LinkEntity(code, url, false, now)));
            } catch (DataIntegrityViolationException e) {
                log.warn("Short code collision on attempt {}", attempt);
            }
        }
        throw new CodeSpaceExhaustedException("Could not allocate a unique short code; try again.");
    }

    public Link resolve(String code) {
        if (!Aliases.isValidCode(code)) {
            throw new LinkNotFoundException("No link with code '" + code + "'.");
        }
        Link link = cache.get(code).orElse(null);
        if (link == null) {
            link = links.findByCodeAndDeletedAtIsNull(code)
                    .map(Link::from)
                    .orElseThrow(() -> new LinkNotFoundException("No link with code '" + code + "'."));
            cache.put(link);
        }
        return link;
    }

    /** Best effort: analytics must never break a redirect. Returns true if the click was stored. */
    public boolean recordClick(Link link, ClickContext context) {
        try {
            clicks.save(new ClickEntity(
                    link.id(),
                    clock.instant(),
                    clip(context.referrer()),
                    clip(context.userAgent()),
                    visitorHasher.hash(context.clientIp())));
            return true;
        } catch (RuntimeException e) {
            log.warn("Failed to record click for {}", link.code(), e);
            return false;
        }
    }

    public LinkStats stats(String code, int days) {
        Link link = resolve(code);
        Instant since = clock.instant().minus(Duration.ofDays(days));
        Map<LocalDate, Long> perDay = new TreeMap<>();
        for (Instant at : clicks.findClickTimesSince(link.id(), since)) {
            perDay.merge(LocalDate.ofInstant(at, ZoneOffset.UTC), 1L, Long::sum);
        }
        List<DailyCount> daily = perDay.entrySet().stream()
                .map(e -> new DailyCount(e.getKey(), e.getValue()))
                .toList();
        return new LinkStats(link, clicks.countByLinkId(link.id()), daily, clicks.topReferrers(link.id(), Limit.of(5)));
    }

    @Transactional
    public void delete(String code) {
        LinkEntity entity = links.findByCodeAndDeletedAtIsNull(code)
                .orElseThrow(() -> new LinkNotFoundException("No link with code '" + code + "'."));
        entity.markDeleted(clock.instant());
        cache.invalidate(code);
    }

    public String shortUrl(Link link) {
        return properties.baseUrl() + "/" + link.code();
    }

    private static String clip(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.length() > MAX_HEADER_LENGTH ? value.substring(0, MAX_HEADER_LENGTH) : value;
    }
}
