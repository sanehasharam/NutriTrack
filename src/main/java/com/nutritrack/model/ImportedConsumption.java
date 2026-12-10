package com.nutritrack.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ImportedConsumption(
        LocalDate date,
        long foodId,
        MealCategory mealCategory,
        BigDecimal quantityGrams
) {
}
