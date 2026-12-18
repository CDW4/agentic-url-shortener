package com.example.shortener.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Groups click times into one count per UTC day, oldest day first. */
final class DailyCounts {

    private DailyCounts() {}

    static List<DailyCount> perUtcDay(Iterable<Instant> clickTimes) {
        Map<LocalDate, Long> perDay = new TreeMap<>();
        for (Instant at : clickTimes) {
            perDay.merge(LocalDate.ofInstant(at, ZoneOffset.UTC), 1L, Long::sum);
        }
        return perDay.entrySet().stream()
                .map(e -> new DailyCount(e.getKey(), e.getValue()))
                .toList();
    }
}
