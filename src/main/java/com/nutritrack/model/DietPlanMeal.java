package com.nutritrack.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record DietPlanMeal(long id, LocalDate date, MealCategory category,
                           List<DietPlanItem> items, boolean completed) {
    public DietPlanMeal {
        items = List.copyOf(items);
    }

    public BigDecimal calories() {
        return total(DietPlanItem::calories);
    }

    public BigDecimal protein() {
        return total(DietPlanItem::protein);
    }

    public BigDecimal carbohydrates() {
        return total(DietPlanItem::carbohydrates);
    }

    public BigDecimal fat() {
        return total(DietPlanItem::fat);
    }

    private BigDecimal total(java.util.function.Function<DietPlanItem, BigDecimal> amount) {
        return items.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
