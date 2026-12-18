package com.example.shortener.config;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/** shortener.rate-limit.* : per-client token bucket settings. */
@Validated
@ConfigurationProperties(prefix = "shortener.rate-limit")
public record RateLimitProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("120") @Min(1) int requestsPerMinute,
        @DefaultValue("30") @Min(1) int burst,
        @DefaultValue("100000") @Min(1) int maxTrackedClients) {}
