package com.nutritrack.util;

import com.nutritrack.model.Consumption;
import com.nutritrack.model.Food;
import com.nutritrack.model.MealCategory;
import com.nutritrack.model.NutritionSummary;
import com.nutritrack.model.NutritionTarget;
import com.nutritrack.model.User;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvExporterTest {
    @Test
    void exportsFoodIdsAndAReportImportCanIdentify() {
        Food food = new Food(7, "Rice, cooked", "Grains", new BigDecimal("130"),
                new BigDecimal("2.7"), new BigDecimal("28"), new BigDecimal("0.3"));
        Consumption entry = new Consumption(1, food, MealCategory.LUNCH, new BigDecimal("150"),
                LocalDateTime.of(2026, 11, 26, 12, 0));
        NutritionSummary summary = new NutritionSummary(List.of(entry), new BigDecimal("195"),
                new BigDecimal("4.05"), new BigDecimal("42"), new BigDecimal("0.45"));

        String csv = CsvExporter.exportToString(new User(1, "Saneha", "user@example.com", ""),
                LocalDate.of(2026, 11, 26), summary,
                new NutritionTarget(new BigDecimal("2000"), new BigDecimal("60"),
                        new BigDecimal("250"), new BigDecimal("65")));

        assertTrue(csv.contains("Date,User,Food ID,Food,Meal,Quantity (g)"));
        assertTrue(csv.contains("\"2026-11-26\",\"Saneha\",7,\"Rice, cooked\",\"LUNCH\",150"));
        assertTrue(csv.contains("TOTAL,,,,,,195,4.05,42,0.45"));
    }
}
