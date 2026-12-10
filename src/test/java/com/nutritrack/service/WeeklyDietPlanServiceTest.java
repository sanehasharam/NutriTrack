package com.nutritrack.service;

import com.nutritrack.model.ActivityLevel;
import com.nutritrack.model.DietaryPreference;
import com.nutritrack.model.Food;
import com.nutritrack.model.HealthProfile;
import com.nutritrack.model.MealCategory;
import com.nutritrack.model.WeightGoal;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeeklyDietPlanServiceTest {
    private static final List<Food> FOODS = List.of(
            food(1, "Poha, cooked", "Grains", "130", "2.5", "23", "3"),
            food(2, "Milk, whole", "Dairy", "61", "3.15", "4.8", "3.25"),
            food(3, "Rice, white cooked", "Grains", "130", "2.69", "28.17", "0.28"),
            food(4, "Toor dal, cooked", "Grains", "120", "6.8", "20.2", "0.4"),
            food(5, "Apple, raw", "Fruits", "52", "0.26", "13.81", "0.17"),
            food(6, "Chicken breast, cooked", "Protein", "165", "31.02", "0", "3.57"),
            food(7, "Samosa, vegetable", "Fast Food", "262", "5.5", "30", "13"),
            food(8, "Oats, dry", "Grains", "389", "16.9", "66.3", "6.9"),
            food(9, "Sambar, cooked", "Vegetables", "80", "3.5", "13", "2"),
            food(10, "Besan chilla", "Grains", "165", "8.5", "21", "5.5"),
            food(11, "Dalia, cooked", "Grains", "83", "3.1", "18.7", "0.2"),
            food(12, "Sprouts, mixed", "Vegetables", "100", "7", "16", "1"),
            food(13, "Whole wheat toast", "Grains", "265", "9", "49", "3.2"),
            food(14, "Mixed vegetable sabzi", "Vegetables", "85", "2.4", "11", "3.5"),
            food(15, "Aloo gobi sabzi", "Vegetables", "90", "3", "14", "2.5"),
            food(16, "Vegetable khichdi", "Grains", "120", "4", "20", "2.5"),
            food(17, "Vegetable pulao", "Grains", "155", "4", "27", "3.5"),
            food(18, "Soy milk, unsweetened", "Beverages", "33", "3.3", "1.8", "1.8"),
            food(19, "Tofu", "Vegetables", "76", "8.1", "1.9", "4.8"),
            food(20, "Idli", "Grains", "58", "2", "12", "0.4"),
            food(21, "Upma, cooked", "Grains", "160", "4", "25", "5"),
            food(22, "Roti, whole wheat", "Grains", "297", "9", "46", "7.5"),
            food(23, "Rice, brown cooked", "Grains", "123", "2.74", "25.58", "0.97"),
            food(24, "Rajma, cooked", "Grains", "127", "8.67", "22.8", "0.5"),
            food(25, "Chickpeas, boiled", "Grains", "164", "8.86", "27.42", "2.59"),
            food(26, "Paneer", "Dairy", "265", "18.3", "1.2", "20.8"),
            food(27, "Curd, plain whole-milk", "Dairy", "61", "3.47", "4.66", "3.25")
    );

    @Test
    void generatesFourMealsForSevenDaysAndFiltersVegetarianFoods() {
        var meals = WeeklyDietPlanService.generate(profile(DietaryPreference.VEGETARIAN),
                new BigDecimal("2000"), LocalDate.of(2026, 12, 7), FOODS);

        assertEquals(28, meals.size());
        assertEquals(4, meals.stream().filter(meal -> meal.date().equals(LocalDate.of(2026, 12, 7))).count());
        assertTrue(meals.stream().allMatch(meal -> meal.items().stream()
                .noneMatch(item -> item.food().category().equals("Protein")
                        || item.food().category().equals("Fast Food"))));
        var monday = meals.stream().filter(meal -> meal.date().equals(LocalDate.of(2026, 12, 7)))
                .toList();
        BigDecimal plannedCalories = monday.stream().map(meal -> meal.calories())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertTrue(plannedCalories.compareTo(new BigDecimal("1990")) > 0);
        assertTrue(plannedCalories.compareTo(new BigDecimal("2010")) < 0);
        assertTrue(monday.stream().anyMatch(meal -> meal.category() == MealCategory.BREAKFAST));
        var breakfasts = meals.stream().filter(meal -> meal.category() == MealCategory.BREAKFAST)
                .map(meal -> meal.items().stream().map(item -> item.food().name())
                        .collect(java.util.stream.Collectors.joining(" + ")))
                .distinct().count();
        assertEquals(7L, breakfasts);
        var mondayLunch = monday.stream().filter(meal -> meal.category() == MealCategory.LUNCH)
                .findFirst().orElseThrow();
        assertTrue(mondayLunch.items().stream().anyMatch(item -> item.food().name().contains("Toor dal")));
        assertTrue(mondayLunch.items().stream().anyMatch(item -> item.food().name().contains("Rice")));
        var thursdayDinner = meals.stream()
                .filter(meal -> meal.date().equals(LocalDate.of(2026, 12, 10))
                        && meal.category() == MealCategory.DINNER)
                .findFirst().orElseThrow();
        assertEquals("Vegetable khichdi", thursdayDinner.items().get(0).food().name());
    }

    @Test
    void veganPlanExcludesAnimalAndDairyFoods() {
        var meals = WeeklyDietPlanService.generate(profile(DietaryPreference.VEGAN),
                new BigDecimal("2000"), LocalDate.of(2026, 12, 7), FOODS);

        assertFalse(meals.stream().flatMap(meal -> meal.items().stream())
                .anyMatch(item -> item.food().category().equals("Dairy")
                        || item.food().category().equals("Protein")
                        || (item.food().name().toLowerCase().contains("milk")
                        && !item.food().name().toLowerCase().contains("soy milk"))));
    }

    @Test
    void nonVegetarianPlanIncludesAnimalProteinOptions() {
        var meals = WeeklyDietPlanService.generate(profile(DietaryPreference.NON_VEGETARIAN),
                new BigDecimal("2000"), LocalDate.of(2026, 12, 7), FOODS);

        assertTrue(meals.stream().flatMap(meal -> meal.items().stream())
                .anyMatch(item -> item.food().category().equals("Protein")));
    }

    private HealthProfile profile(DietaryPreference preference) {
        return new HealthProfile(30, com.nutritrack.model.BiologicalSex.FEMALE,
                new BigDecimal("165"), new BigDecimal("65"), ActivityLevel.MODERATE, preference,
                WeightGoal.WEIGHT_MAINTENANCE, null);
    }

    private static Food food(long id, String name, String category, String calories,
                             String protein, String carbs, String fat) {
        return new Food(id, name, category, new BigDecimal(calories), new BigDecimal(protein),
                new BigDecimal(carbs), new BigDecimal(fat));
    }
}
