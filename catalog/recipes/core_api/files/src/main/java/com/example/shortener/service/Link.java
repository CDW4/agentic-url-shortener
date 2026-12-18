package com.example.shortener.service;

import com.example.shortener.persistence.LinkEntity;
import java.time.Instant;

/** Immutable view of a link, safe to cache and share between threads. */
public record Link(long id, String code, String targetUrl, boolean custom, Instant createdAt) {

    static Link from(LinkEntity entity) {
        return new Link(entity.getId(), entity.getCode(), entity.getTargetUrl(), entity.isCustom(), entity.getCreatedAt());
    }
}
