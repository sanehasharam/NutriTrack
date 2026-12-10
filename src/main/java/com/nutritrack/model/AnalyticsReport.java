package com.nutritrack.model;

import java.time.LocalDate;
import java.util.List;

public record AnalyticsReport(
        String period,
        LocalDate startDate,
        LocalDate endDate,
        List<DailyAnalytics> days,
        List<WeightEntry> weightHistory,
        int trackedDays,
        int goalAchievementPercent
) {
    public AnalyticsReport {
        days = List.copyOf(days);
        weightHistory = List.copyOf(weightHistory);
    }
}
