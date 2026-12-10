package com.nutritrack.service;

import com.nutritrack.model.NutritionSummary;
import com.nutritrack.model.NutritionTarget;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class NutritionAlertService {
    public List<String> alerts(NutritionSummary summary, NutritionTarget target, BigDecimal water,
                               BigDecimal waterTarget, LocalDate date, LocalDateTime now) {
        List<String> messages = new ArrayList<>();
        if (date.isAfter(now.toLocalDate())) {
            return messages;
        }
        if (date.equals(now.toLocalDate()) && waterTarget != null && waterTarget.signum() > 0) {
            double elapsed = now.toLocalTime().toSecondOfDay() / 86400.0;
            BigDecimal expected = waterTarget.multiply(BigDecimal.valueOf(elapsed));
            if (elapsed >= 0.25 && elapsed <= 0.9 && water.compareTo(expected) < 0) {
                messages.add("Water intake is below the expected progress for today.");
            }
        }
        if (target == null) {
            return messages;
        }
        addExceeded(messages, "calorie", summary.calories(), target.calories());
        addExceeded(messages, "carbohydrate", summary.carbohydrates(), target.carbohydrates());
        addExceeded(messages, "fat", summary.fat(), target.fat());

        boolean endOfDay = date.isBefore(now.toLocalDate()) || now.getHour() >= 20;
        if (endOfDay && target.protein().signum() > 0
                && summary.protein().compareTo(target.protein().multiply(new BigDecimal("0.8"))) < 0) {
            messages.add("Protein intake is significantly below your daily target.");
        }
        boolean goalsReached = target.calories().signum() > 0
                && summary.calories().compareTo(target.calories().multiply(new BigDecimal("0.9"))) >= 0
                && summary.calories().compareTo(target.calories()) <= 0
                && target.protein().signum() > 0 && summary.protein().compareTo(target.protein()) >= 0
                && target.carbohydrates().signum() > 0
                && summary.carbohydrates().compareTo(target.carbohydrates()) <= 0
                && target.fat().signum() > 0 && summary.fat().compareTo(target.fat()) <= 0;
        if (goalsReached) {
            messages.add("Congratulations! You have achieved your daily nutrition goals.");
        }
        return messages;
    }

    private void addExceeded(List<String> messages, String nutrient, BigDecimal amount, BigDecimal target) {
        if (target.signum() > 0 && amount.compareTo(target) > 0) {
            BigDecimal excess = amount.subtract(target).setScale(1, RoundingMode.HALF_UP);
            String unit = nutrient.equals("calorie") ? " kcal" : " g";
            messages.add("You have exceeded your daily " + nutrient + " target by " + excess + unit + ".");
        }
    }
}
