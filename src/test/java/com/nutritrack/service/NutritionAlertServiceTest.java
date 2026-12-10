package com.nutritrack.service;

import com.nutritrack.model.NutritionSummary;
import com.nutritrack.model.NutritionTarget;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class NutritionAlertServiceTest {
    @Test
    void reportsExceededTargetsProteinDeficitAndWaterProgress() {
        NutritionAlertService service = new NutritionAlertService();
        NutritionSummary summary = new NutritionSummary(List.of(),
                new BigDecimal("2150"), new BigDecimal("60"), new BigDecimal("260"),
                new BigDecimal("75"));

        List<String> alerts = service.alerts(summary,
                new NutritionTarget(new BigDecimal("2000"), new BigDecimal("100"),
                        new BigDecimal("250"), new BigDecimal("70")),
                new BigDecimal("400"), new BigDecimal("2000"),
                LocalDate.of(2026, 12, 10), LocalDateTime.of(2026, 12, 10, 21, 0));

        assertTrue(alerts.contains("You have exceeded your daily calorie target by 150.0 kcal."));
        assertTrue(alerts.contains("You have exceeded your daily carbohydrate target by 10.0 g."));
        assertTrue(alerts.contains("You have exceeded your daily fat target by 5.0 g."));
        assertTrue(alerts.contains("Protein intake is significantly below your daily target."));
        assertTrue(alerts.contains("Water intake is below the expected progress for today."));
    }

    @Test
    void congratulatesGoalsWithoutTreatingFutureDatesAsCurrentAlerts() {
        NutritionAlertService service = new NutritionAlertService();
        NutritionSummary summary = new NutritionSummary(List.of(),
                new BigDecimal("1950"), new BigDecimal("100"), new BigDecimal("200"),
                new BigDecimal("60"));
        NutritionTarget target = new NutritionTarget(new BigDecimal("2000"), new BigDecimal("100"),
                new BigDecimal("220"), new BigDecimal("70"));

        List<String> achieved = service.alerts(summary, target, BigDecimal.ZERO,
                new BigDecimal("2000"), LocalDate.of(2026, 12, 10),
                LocalDateTime.of(2026, 12, 10, 12, 0));
        List<String> future = service.alerts(summary, target, BigDecimal.ZERO,
                new BigDecimal("2000"), LocalDate.of(2026, 12, 11),
                LocalDateTime.of(2026, 12, 10, 12, 0));

        assertTrue(achieved.contains("Congratulations! You have achieved your daily nutrition goals."));
        assertTrue(future.isEmpty());
    }
}
