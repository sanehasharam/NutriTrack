package com.nutritrack.model;

import java.math.BigDecimal;

public record HealthAnalysis(
        HealthProfile profile,
        BigDecimal bmi,
        String bmiCategory,
        BigDecimal bmrCalories,
        BigDecimal tdeeCalories,
        NutritionTarget recommendedTargets
) {
}
