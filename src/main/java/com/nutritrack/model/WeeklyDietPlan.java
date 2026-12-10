package com.nutritrack.model;

import java.time.LocalDate;
import java.util.List;

public record WeeklyDietPlan(LocalDate weekStartDate, String profileSignature, List<DietPlanMeal> meals) {
    public WeeklyDietPlan {
        meals = List.copyOf(meals);
    }
}
