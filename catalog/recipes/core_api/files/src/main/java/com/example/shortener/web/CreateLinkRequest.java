package com.example.shortener.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateLinkRequest(
        @Schema(example = "https://example.com/docs") @NotBlank @Size(max = 4096) String url,
        @Schema(example = "launch-2026") @Size(min = 3, max = 32) String customAlias) {}
