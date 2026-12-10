package com.nutritrack.model;

import java.math.BigDecimal;

public record HealthProfile(
        int age,
        BiologicalSex sex,
        BigDecimal heightCm,
        BigDecimal weightKg,
        ActivityLevel activityLevel,
        DietaryPreference dietaryPreference,
        WeightGoal weightGoal,
        BigDecimal goalWeightKg
) {
}
