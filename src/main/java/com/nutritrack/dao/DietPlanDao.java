package com.nutritrack.dao;

import com.nutritrack.database.DatabaseConnection;
import com.nutritrack.model.DietPlanItem;
import com.nutritrack.model.DietPlanMeal;
import com.nutritrack.model.Food;
import com.nutritrack.model.MealCategory;
import com.nutritrack.model.WeeklyDietPlan;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class DietPlanDao {
    private final DatabaseConnection database;

    public DietPlanDao(DatabaseConnection database) {
        this.database = database;
    }

    public Optional<WeeklyDietPlan> findByUser(long userId) throws SQLException {
        String planSql = "SELECT id, week_start_date, profile_signature FROM weekly_diet_plans WHERE user_id = ?";
        try (var connection = database.open();
             var statement = connection.prepareStatement(planSql)) {
            statement.setLong(1, userId);
            try (var result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                long planId = result.getLong("id");
                LocalDate weekStart = result.getDate("week_start_date").toLocalDate();
                String signature = result.getString("profile_signature");
                return Optional.of(new WeeklyDietPlan(weekStart, signature, findMeals(connection, planId)));
            }
        }
    }

    public void replace(long userId, LocalDate weekStart, String profileSignature,
                        List<DietPlanMeal> meals) throws SQLException {
        String deleteSql = "DELETE FROM weekly_diet_plans WHERE user_id = ?";
        String insertPlanSql = "INSERT INTO weekly_diet_plans (user_id, week_start_date, profile_signature) "
                + "VALUES (?, ?, ?)";
        String insertMealSql = "INSERT INTO weekly_diet_meals (plan_id, meal_date, meal_category, completed) "
                + "VALUES (?, ?, ?, FALSE)";
        String insertItemSql = "INSERT INTO weekly_diet_items (meal_id, food_id, quantity_grams) "
                + "VALUES (?, ?, ?)";
        try (var connection = database.open()) {
            connection.setAutoCommit(false);
            try {
                try (var statement = connection.prepareStatement(deleteSql)) {
                    statement.setLong(1, userId);
                    statement.executeUpdate();
                }
                long planId;
                try (var statement = connection.prepareStatement(insertPlanSql, Statement.RETURN_GENERATED_KEYS)) {
                    statement.setLong(1, userId);
                    statement.setDate(2, Date.valueOf(weekStart));
                    statement.setString(3, profileSignature);
                    statement.executeUpdate();
                    try (var keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("Creating the weekly diet plan did not return an ID.");
                        }
                        planId = keys.getLong(1);
                    }
                }
                for (DietPlanMeal meal : meals) {
                    long mealId;
                    try (var statement = connection.prepareStatement(insertMealSql, Statement.RETURN_GENERATED_KEYS)) {
                        statement.setLong(1, planId);
                        statement.setDate(2, Date.valueOf(meal.date()));
                        statement.setString(3, meal.category().name());
                        statement.executeUpdate();
                        try (var keys = statement.getGeneratedKeys()) {
                            if (!keys.next()) {
                                throw new SQLException("Creating a planned meal did not return an ID.");
                            }
                            mealId = keys.getLong(1);
                        }
                    }
                    try (var statement = connection.prepareStatement(insertItemSql)) {
                        for (DietPlanItem item : meal.items()) {
                            statement.setLong(1, mealId);
                            statement.setLong(2, item.food().id());
                            statement.setBigDecimal(3, item.quantityGrams());
                            statement.addBatch();
                        }
                        statement.executeBatch();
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

    public boolean setCompleted(long userId, long mealId, boolean completed) throws SQLException {
        try (var connection = database.open()) {
            connection.setAutoCommit(false);
            try {
                boolean wasCompleted;
                LocalDate mealDate;
                MealCategory category;
                try (var statement = connection.prepareStatement("""
                        SELECT meal.completed, meal.meal_date, meal.meal_category
                        FROM weekly_diet_meals AS meal
                        JOIN weekly_diet_plans AS plan ON plan.id = meal.plan_id
                        WHERE meal.id = ? AND plan.user_id = ?
                        FOR UPDATE
                        """)) {
                    statement.setLong(1, mealId);
                    statement.setLong(2, userId);
                    try (var result = statement.executeQuery()) {
                        if (!result.next()) {
                            connection.rollback();
                            return false;
                        }
                        wasCompleted = result.getBoolean("completed");
                        mealDate = result.getDate("meal_date").toLocalDate();
                        category = MealCategory.valueOf(result.getString("meal_category"));
                    }
                }

                if (completed != wasCompleted) {
                    if (completed) {
                        logPlannedMeal(connection, userId, mealId, mealDate, category);
                    } else {
                        removePlannedMealLogs(connection, userId, mealId);
                    }
                    try (var statement = connection.prepareStatement(
                            "UPDATE weekly_diet_meals SET completed = ? WHERE id = ?")) {
                        statement.setBoolean(1, completed);
                        statement.setLong(2, mealId);
                        statement.executeUpdate();
                    }
                }
                connection.commit();
                return true;
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    private void logPlannedMeal(java.sql.Connection connection, long userId, long mealId,
                                LocalDate mealDate, MealCategory category) throws SQLException {
        String itemsSql = "SELECT food_id, quantity_grams FROM weekly_diet_items WHERE meal_id = ?";
        String insertLogSql = """
                INSERT INTO consumption_logs (user_id, food_id, meal_category, quantity_grams, consumed_at)
                VALUES (?, ?, ?, ?, ?)
                """;
        String linkSql = "INSERT INTO weekly_diet_meal_logs (meal_id, consumption_id) VALUES (?, ?)";
        try (var items = connection.prepareStatement(itemsSql);
             var insertLog = connection.prepareStatement(insertLogSql, Statement.RETURN_GENERATED_KEYS);
             var link = connection.prepareStatement(linkSql)) {
            items.setLong(1, mealId);
            try (var result = items.executeQuery()) {
                while (result.next()) {
                    insertLog.setLong(1, userId);
                    insertLog.setLong(2, result.getLong("food_id"));
                    insertLog.setString(3, category.name());
                    insertLog.setBigDecimal(4, result.getBigDecimal("quantity_grams"));
                    insertLog.setTimestamp(5, java.sql.Timestamp.valueOf(mealDate.atTime(12, 0)));
                    insertLog.executeUpdate();
                    try (var keys = insertLog.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("Logging a completed diet-plan meal did not return an ID.");
                        }
                        link.setLong(1, mealId);
                        link.setLong(2, keys.getLong(1));
                        link.executeUpdate();
                    }
                }
            }
        }
    }

    private void removePlannedMealLogs(java.sql.Connection connection, long userId, long mealId)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                DELETE FROM consumption_logs
                WHERE user_id = ? AND id IN (
                    SELECT consumption_id FROM weekly_diet_meal_logs WHERE meal_id = ?
                )
                """)) {
            statement.setLong(1, userId);
            statement.setLong(2, mealId);
            statement.executeUpdate();
        }
    }

    private List<DietPlanMeal> findMeals(java.sql.Connection connection, long planId) throws SQLException {
        String sql = """
                SELECT meal.id AS meal_id, meal.meal_date, meal.meal_category, meal.completed,
                       food.id AS food_id, food.name, food.category, food.calories_per_100g,
                       food.protein_per_100g, food.carbohydrates_per_100g, food.fat_per_100g,
                       food.cup_grams, food.piece_grams, food.serving_grams, item.quantity_grams
                FROM weekly_diet_meals AS meal
                JOIN weekly_diet_items AS item ON item.meal_id = meal.id
                JOIN foods AS food ON food.id = item.food_id
                WHERE meal.plan_id = ?
                ORDER BY meal.meal_date, FIELD(meal.meal_category, 'BREAKFAST', 'LUNCH', 'DINNER', 'SNACKS')
                """;
        List<DietPlanMeal> meals = new ArrayList<>();
        MealAccumulator current = null;
        try (var statement = connection.prepareStatement(sql)) {
            statement.setLong(1, planId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    long mealId = result.getLong("meal_id");
                    if (current == null || current.id != mealId) {
                        if (current != null) {
                            meals.add(current.toMeal());
                        }
                        current = new MealAccumulator(mealId, result.getDate("meal_date").toLocalDate(),
                                MealCategory.valueOf(result.getString("meal_category")),
                                result.getBoolean("completed"));
                    }
                    current.items.add(new DietPlanItem(food(result), result.getBigDecimal("quantity_grams")));
                }
            }
        }
        if (current != null) {
            meals.add(current.toMeal());
        }
        return meals;
    }

    private Food food(ResultSet result) throws SQLException {
        return new Food(result.getLong("food_id"), result.getString("name"), result.getString("category"),
                result.getBigDecimal("calories_per_100g"), result.getBigDecimal("protein_per_100g"),
                result.getBigDecimal("carbohydrates_per_100g"), result.getBigDecimal("fat_per_100g"),
                result.getBigDecimal("cup_grams"), result.getBigDecimal("piece_grams"),
                result.getBigDecimal("serving_grams"));
    }

    private static final class MealAccumulator {
        private final long id;
        private final LocalDate date;
        private final MealCategory category;
        private final boolean completed;
        private final List<DietPlanItem> items = new ArrayList<>();

        private MealAccumulator(long id, LocalDate date, MealCategory category, boolean completed) {
            this.id = id;
            this.date = date;
            this.category = category;
            this.completed = completed;
        }

        private DietPlanMeal toMeal() {
            return new DietPlanMeal(id, date, category, items, completed);
        }
    }

}
