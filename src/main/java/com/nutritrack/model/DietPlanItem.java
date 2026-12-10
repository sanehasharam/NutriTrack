package com.nutritrack.model;

import java.math.BigDecimal;

public record DietPlanItem(Food food, BigDecimal quantityGrams) {
    public BigDecimal calories() {
        return amount(food.caloriesPer100g());
    }

    public BigDecimal protein() {
        return amount(food.proteinPer100g());
    }

    public BigDecimal carbohydrates() {
        return amount(food.carbohydratesPer100g());
    }

    public BigDecimal fat() {
        return amount(food.fatPer100g());
    }

    private BigDecimal amount(BigDecimal per100g) {
        return per100g.multiply(quantityGrams).divide(BigDecimal.valueOf(100), 2,
                java.math.RoundingMode.HALF_UP);
    }
}
