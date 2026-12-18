package com.example.shortener.service;

import com.example.shortener.config.ShortenerProperties;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import java.time.Duration;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * In-process cache for the redirect hot path. Bounded in size, entries expire after a TTL,
 * and deletes invalidate immediately on this instance. Across instances staleness is
 * bounded by the TTL; a shared cache is the scale-out path.
 */
@Component
public class LinkCache {

    private final Cache<String, Link> cache;

    public LinkCache(ShortenerProperties properties) {
        this.cache = Caffeine.newBuilder()
                .maximumSize(properties.cacheMaxEntries())
                .expireAfterWrite(Duration.ofSeconds(properties.cacheTtlSeconds()))
                .recordStats()
                .build();
    }

    public Optional<Link> get(String code) {
        return Optional.ofNullable(cache.getIfPresent(code));
    }

    public void put(Link link) {
        cache.put(link.code(), link);
    }

    public void invalidate(String code) {
        cache.invalidate(code);
    }

    public CacheStats stats() {
        return cache.stats();
    }
}
