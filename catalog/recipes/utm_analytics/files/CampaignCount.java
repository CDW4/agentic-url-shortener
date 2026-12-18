package com.example.shortener.persistence;

/** Query projection: clicks per (source, medium, campaign); "(none)" when a tag was absent. */
public record CampaignCount(String source, String medium, String campaign, long clicks) {}
