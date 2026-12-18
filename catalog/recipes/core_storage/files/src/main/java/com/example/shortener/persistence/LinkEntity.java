package com.example.shortener.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "links")
public class LinkEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(name = "target_url", nullable = false, length = 4096)
    private String targetUrl;

    @Column(name = "is_custom", nullable = false)
    private boolean custom;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Soft delete keeps analytics history and guarantees a code is never re-issued. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected LinkEntity() {
        // for JPA
    }

    public LinkEntity(String code, String targetUrl, boolean custom, Instant createdAt) {
        this.code = code;
        this.targetUrl = targetUrl;
        this.custom = custom;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getTargetUrl() {
        return targetUrl;
    }

    public boolean isCustom() {
        return custom;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public void markDeleted(Instant at) {
        this.deletedAt = at;
    }
}
