package com.example.shortener.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Service settings, bound from {@code shortener.*} properties or SHORTENER_* environment
 * variables and validated at startup, so a bad configuration fails fast.
 *
 * <p>There is deliberately no default API key: with none configured the write API is
 * disabled (fail closed).
 */
@Validated
@ConfigurationProperties(prefix = "shortener")
public record ShortenerProperties(
        @DefaultValue("http://localhost:8080") @NotBlank String baseUrl,
        @DefaultValue List<String> apiKeys,
        @DefaultValue("7") @Min(5) @Max(32) int codeLength,
        @DefaultValue("2048") @Min(16) int maxUrlLength,
        @DefaultValue("300") @Min(1) long cacheTtlSeconds,
        @DefaultValue("10000") @Min(1) long cacheMaxEntries,
        @DefaultValue("dev-only-salt") @NotBlank String visitorHashSalt,
        @DefaultValue("5") @Min(1) int maxCodeAttempts) {

    public ShortenerProperties {
        apiKeys = apiKeys == null ? List.of() : apiKeys.stream().map(String::trim).filter(k -> !k.isEmpty()).toList();
        baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }
}
