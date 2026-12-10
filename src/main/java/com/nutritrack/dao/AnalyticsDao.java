package com.nutritrack.dao;

import com.nutritrack.database.DatabaseConnection;
import com.nutritrack.model.DailyAnalytics;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

public class AnalyticsDao {
    private final DatabaseConnection database;

    public AnalyticsDao(DatabaseConnection database) {
        this.database = database;
    }

    public Map<LocalDate, DailyAnalytics> findByUserAndRange(long userId, LocalDate start, LocalDate end)
            throws SQLException {
        Map<LocalDate, DailyAnalytics> days = new HashMap<>();
        String foodSql = """
                SELECT DATE(c.consumed_at) AS report_date,
                       SUM(f.calories_per_100g * c.quantity_grams / 100) AS calories,
                       SUM(f.protein_per_100g * c.quantity_grams / 100) AS protein,
                       SUM(f.carbohydrates_per_100g * c.quantity_grams / 100) AS carbohydrates,
                       SUM(f.fat_per_100g * c.quantity_grams / 100) AS fat
                FROM consumption_logs c JOIN foods f ON f.id = c.food_id
                WHERE c.user_id = ? AND c.consumed_at >= ? AND c.consumed_at < ?
                GROUP BY DATE(c.consumed_at)
                """;
        try (var connection = database.open();
             var statement = connection.prepareStatement(foodSql)) {
            statement.setLong(1, userId);
            statement.setTimestamp(2, java.sql.Timestamp.valueOf(start.atStartOfDay()));
            statement.setTimestamp(3, java.sql.Timestamp.valueOf(end.plusDays(1).atStartOfDay()));
            try (var result = statement.executeQuery()) {
                while (result.next()) {
                    LocalDate date = result.getDate("report_date").toLocalDate();
                    days.put(date, new DailyAnalytics(date, result.getBigDecimal("calories"),
                            result.getBigDecimal("protein"), result.getBigDecimal("carbohydrates"),
                            result.getBigDecimal("fat"), BigDecimal.ZERO));
                }
            }
        }

        String waterSql = """
                SELECT DATE(consumed_at) AS report_date, SUM(intake_ml) AS water_ml
                FROM water_intake
                WHERE user_id = ? AND consumed_at >= ? AND consumed_at < ?
                GROUP BY DATE(consumed_at)
                """;
        try (var connection = database.open();
             var statement = connection.prepareStatement(waterSql)) {
            statement.setLong(1, userId);
            statement.setTimestamp(2, java.sql.Timestamp.valueOf(start.atStartOfDay()));
            statement.setTimestamp(3, java.sql.Timestamp.valueOf(end.plusDays(1).atStartOfDay()));
            try (var result = statement.executeQuery()) {
                while (result.next()) {
                    LocalDate date = result.getDate("report_date").toLocalDate();
                    DailyAnalytics current = days.getOrDefault(date, empty(date));
                    days.put(date, new DailyAnalytics(date, current.calories(), current.protein(),
                            current.carbohydrates(), current.fat(), result.getBigDecimal("water_ml")));
                }
            }
        }
        return days;
    }

    private DailyAnalytics empty(LocalDate date) {
        return new DailyAnalytics(date, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO);
    }
}
