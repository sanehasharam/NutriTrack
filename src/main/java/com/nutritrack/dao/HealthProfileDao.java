package com.nutritrack.dao;

import com.nutritrack.database.DatabaseConnection;
import com.nutritrack.model.ActivityLevel;
import com.nutritrack.model.BiologicalSex;
import com.nutritrack.model.DietaryPreference;
import com.nutritrack.model.HealthProfile;
import com.nutritrack.model.WeightEntry;
import com.nutritrack.model.WeightGoal;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class HealthProfileDao {
    private final DatabaseConnection database;

    public HealthProfileDao(DatabaseConnection database) {
        this.database = database;
    }

    public Optional<HealthProfile> findByUser(long userId) throws SQLException {
        String sql = "SELECT age, sex, height_cm, weight_kg, activity_level, dietary_preference, "
                + "weight_goal, goal_weight_kg FROM health_profiles WHERE user_id = ?";
        try (var connection = database.open();
             var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            try (var result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                return Optional.of(new HealthProfile(result.getInt("age"),
                        BiologicalSex.valueOf(result.getString("sex")),
                        result.getBigDecimal("height_cm"), result.getBigDecimal("weight_kg"),
                        ActivityLevel.valueOf(result.getString("activity_level")),
                        DietaryPreference.valueOf(result.getString("dietary_preference")),
                        WeightGoal.valueOf(result.getString("weight_goal")),
                        result.getBigDecimal("goal_weight_kg")));
            }
        }
    }

    public void save(long userId, HealthProfile profile) throws SQLException {
        String sql = """
                INSERT INTO health_profiles
                    (user_id, age, sex, height_cm, weight_kg, activity_level, dietary_preference,
                     weight_goal, goal_weight_kg)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE age = VALUES(age), sex = VALUES(sex),
                    height_cm = VALUES(height_cm), weight_kg = VALUES(weight_kg),
                    activity_level = VALUES(activity_level), dietary_preference = VALUES(dietary_preference),
                    weight_goal = VALUES(weight_goal), goal_weight_kg = VALUES(goal_weight_kg)
                """;
        try (var connection = database.open()) {
            connection.setAutoCommit(false);
            try {
                var previous = findWeight(connection, userId);
                try (var statement = connection.prepareStatement(sql)) {
                    statement.setLong(1, userId);
                    statement.setInt(2, profile.age());
                    statement.setString(3, profile.sex().name());
                    statement.setBigDecimal(4, profile.heightCm());
                    statement.setBigDecimal(5, profile.weightKg());
                    statement.setString(6, profile.activityLevel().name());
                    statement.setString(7, profile.dietaryPreference().name());
                    statement.setString(8, profile.weightGoal().name());
                    statement.setBigDecimal(9, profile.goalWeightKg());
                    statement.executeUpdate();
                }
                if (previous.isEmpty() || previous.get().compareTo(profile.weightKg()) != 0) {
                    try (var statement = connection.prepareStatement(
                            "INSERT INTO weight_history (user_id, weight_kg, recorded_at) "
                                    + "VALUES (?, ?, CURRENT_TIMESTAMP)")) {
                        statement.setLong(1, userId);
                        statement.setBigDecimal(2, profile.weightKg());
                        statement.executeUpdate();
                    }
                }
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    public List<WeightEntry> weightHistory(long userId, java.time.LocalDate start, java.time.LocalDate end)
            throws SQLException {
        String sql = "SELECT DATE(recorded_at) AS recorded_date, weight_kg FROM weight_history "
                + "WHERE user_id = ? AND recorded_at >= ? AND recorded_at < ? ORDER BY recorded_at";
        try (var connection = database.open();
             var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.setTimestamp(2, java.sql.Timestamp.valueOf(start.atStartOfDay()));
            statement.setTimestamp(3, java.sql.Timestamp.valueOf(end.plusDays(1).atStartOfDay()));
            try (var result = statement.executeQuery()) {
                List<WeightEntry> entries = new ArrayList<>();
                while (result.next()) {
                    entries.add(new WeightEntry(result.getDate("recorded_date").toLocalDate(),
                            result.getBigDecimal("weight_kg")));
                }
                return entries;
            }
        }
    }

    private Optional<java.math.BigDecimal> findWeight(java.sql.Connection connection, long userId)
            throws SQLException {
        try (var statement = connection.prepareStatement(
                "SELECT weight_kg FROM health_profiles WHERE user_id = ?")) {
            statement.setLong(1, userId);
            try (var result = statement.executeQuery()) {
                return result.next() ? Optional.of(result.getBigDecimal(1)) : Optional.empty();
            }
        }
    }
}
