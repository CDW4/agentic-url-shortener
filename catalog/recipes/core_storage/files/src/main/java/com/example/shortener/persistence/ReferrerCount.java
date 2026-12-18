package com.example.shortener.persistence;

/** Query projection: clicks per referrer ("(direct)" when there was none). */
public record ReferrerCount(String referrer, long clicks) {}
