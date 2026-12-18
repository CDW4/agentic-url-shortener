package com.example.shortener.service;

import com.example.shortener.persistence.ReferrerCount;
import java.util.List;

public record LinkStats(Link link, long totalClicks, List<DailyCount> daily, List<ReferrerCount> topReferrers) {}
