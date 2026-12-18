package com.example.shortener.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class DailyCountsTest {

    @Test
    void noClicksGivesNoDays() {
        assertThat(DailyCounts.perUtcDay(List.of())).isEmpty();
    }

    @Test
    void clicksAreCountedPerUtcDayOldestFirst() {
        List<DailyCount> days = DailyCounts.perUtcDay(List.of(
                Instant.parse("2026-03-02T09:00:00Z"),
                Instant.parse("2026-03-01T23:59:59Z"),
                Instant.parse("2026-03-02T00:00:00Z")));

        assertThat(days).containsExactly(
                new DailyCount(LocalDate.parse("2026-03-01"), 1),
                new DailyCount(LocalDate.parse("2026-03-02"), 2));
    }
}
