package com.example.shortener.web;

import java.time.LocalDate;
import java.util.List;

public record LinkStatsResponse(String code, long totalClicks, List<DailyClicks> daily, List<ReferrerClicks> topReferrers) {

    public record DailyClicks(LocalDate date, long clicks) {}

    public record ReferrerClicks(String referrer, long clicks) {}
}
