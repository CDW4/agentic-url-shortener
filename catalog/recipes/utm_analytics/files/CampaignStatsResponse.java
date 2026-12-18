package com.example.shortener.web;

import java.util.List;

public record CampaignStatsResponse(String code, List<Campaign> campaigns) {

    public record Campaign(String source, String medium, String campaign, long clicks) {}
}
