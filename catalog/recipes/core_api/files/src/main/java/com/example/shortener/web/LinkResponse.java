package com.example.shortener.web;

import java.time.Instant;

public record LinkResponse(String code, String shortUrl, String targetUrl, boolean custom, Instant createdAt) {}
