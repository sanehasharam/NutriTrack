package com.nutritrack.service;

import com.nutritrack.dao.AnalyticsDao;
import com.nutritrack.dao.HealthProfileDao;
import com.nutritrack.dao.TargetDao;
import com.nutritrack.model.AnalyticsReport;
import com.nutritrack.model.DailyAnalytics;
import com.nutritrack.model.NutritionTarget;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class AnalyticsService {
    private final AnalyticsDao analytics;
    private final HealthProfileDao profiles;
    private final TargetDao targets;

    public AnalyticsService(AnalyticsDao analytics, HealthProfileDao profiles, TargetDao targets) {
        this.analytics = analytics;
        this.profiles = profiles;
        this.targets = targets;
    }

    public AnalyticsReport report(long userId, String period, LocalDate referenceDate) throws SQLException {
        LocalDate start;
        LocalDate end;
        String normalized = period == null ? "" : period.trim().toLowerCase();
        if ("week".equals(normalized)) {
            start = referenceDate.with(DayOfWeek.MONDAY);
            end = start.plusDays(6);
        } else if ("month".equals(normalized)) {
            start = referenceDate.withDayOfMonth(1);
            end = referenceDate.withDayOfMonth(referenceDate.lengthOfMonth());
        } else {
            throw new IllegalArgumentException("Analytics period must be week or month.");
        }

        Map<LocalDate, DailyAnalytics> totals = analytics.findByUserAndRange(userId, start, end);
        List<DailyAnalytics> days = new ArrayList<>();
        int trackedDays = 0;
        int achievedDays = 0;
        NutritionTarget target = targets.findByUser(userId).orElse(null);
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            DailyAnalytics entry = totals.getOrDefault(day, empty(day));
            days.add(entry);
            if (entry.calories().signum() > 0) {
                trackedDays++;
                if (target != null && achieved(entry, target)) {
                    achievedDays++;
                }
            }
        }
        int achievement = trackedDays == 0 ? 0
                : BigDecimal.valueOf(achievedDays).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(trackedDays), 0, RoundingMode.HALF_UP).intValue();
        return new AnalyticsReport(normalized, start, end, days,
                profiles.weightHistory(userId, start, end), trackedDays, achievement);
    }

    private boolean achieved(DailyAnalytics day, NutritionTarget target) {
        return target.calories().signum() > 0 && target.protein().signum() > 0
                && target.carbohydrates().signum() > 0 && target.fat().signum() > 0
                && day.calories().compareTo(target.calories()) <= 0
                && day.protein().compareTo(target.protein()) >= 0
                && day.carbohydrates().compareTo(target.carbohydrates()) <= 0
                && day.fat().compareTo(target.fat()) <= 0;
    }

    private DailyAnalytics empty(LocalDate date) {
        return new DailyAnalytics(date, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }
}
