package com.example.shortener.service;

/** What we know about one redirect request, for analytics. */
public record ClickContext(String referrer, String userAgent, String clientIp) {}
