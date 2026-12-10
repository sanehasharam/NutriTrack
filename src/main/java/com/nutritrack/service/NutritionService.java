package com.nutritrack.service;

import com.nutritrack.dao.ConsumptionDao;
import com.nutritrack.dao.TargetDao;
import com.nutritrack.model.Consumption;
import com.nutritrack.model.MealCategory;
import com.nutritrack.model.NutritionSummary;
import com.nutritrack.model.NutritionTarget;
import com.nutritrack.model.WaterIntake;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

public class NutritionService {
    private final ConsumptionDao consumptions;
    private final TargetDao targets;

    public NutritionService(ConsumptionDao consumptions, TargetDao targets) {
        this.consumptions = consumptions;
        this.targets = targets;
    }

    public void log(long userId, long foodId, MealCategory meal, BigDecimal quantity) throws SQLException {
        if (foodId <= 0 || quantity == null || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Food ID and quantity must be greater than zero.");
        }
        consumptions.create(userId, foodId, meal, quantity);
    }

    public NutritionSummary dailySummary(long userId, LocalDate date) throws SQLException {
        List<Consumption> entries = consumptions.findByUserAndDate(userId, date);
        return new NutritionSummary(entries,
                sum(entries, Consumption::calories), sum(entries, Consumption::protein),
                sum(entries, Consumption::carbohydrates), sum(entries, Consumption::fat));
    }

    public void saveTargets(long userId, NutritionTarget target) throws SQLException {
        if (target == null || target.calories() == null || target.protein() == null
                || target.carbohydrates() == null || target.fat() == null
                || target.calories().signum() < 0 || target.protein().signum() < 0
                || target.carbohydrates().signum() < 0 || target.fat().signum() < 0) {
            throw new IllegalArgumentException("All nutrition targets must be zero or greater.");
        }
        targets.save(userId, target);
    }

    public void logWater(long userId, BigDecimal millilitres) throws SQLException {
        if (millilitres == null || millilitres.signum() <= 0) {
            throw new IllegalArgumentException("Water quantity must be greater than zero.");
        }
        consumptions.logWater(userId, millilitres);
    }

    public BigDecimal dailyWaterIntake(long userId, LocalDate date) throws SQLException {
        return consumptions.findDailyWater(userId, date);
    }

    public void saveWaterTarget(long userId, BigDecimal millilitres) throws SQLException {
        if (millilitres == null || millilitres.signum() <= 0) {
            throw new IllegalArgumentException("Daily water target must be greater than zero.");
        }
        targets.saveWaterTarget(userId, millilitres);
    }

    public BigDecimal waterTarget(long userId) throws SQLException {
        return targets.findWaterTarget(userId).orElse(null);
    }

    public List<WaterIntake> waterHistory(long userId, int limit) throws SQLException {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        return consumptions.findWaterHistoryByUser(userId, safeLimit);
    }

    public List<Consumption> consumptionHistory(long userId, int limit) throws SQLException {
        int safeLimit = limit > 0 ? limit : 100;
        return consumptions.findHistoryByUser(userId, safeLimit);
    }

    public NutritionTarget targets(long userId) throws SQLException {
        return targets.findByUser(userId).orElse(null);
    }

    private BigDecimal sum(List<Consumption> entries,
                           java.util.function.Function<Consumption, BigDecimal> amount) {
        return entries.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
