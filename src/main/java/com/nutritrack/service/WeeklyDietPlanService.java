package com.nutritrack.service;

import com.nutritrack.dao.DietPlanDao;
import com.nutritrack.model.DietPlanItem;
import com.nutritrack.model.DietPlanMeal;
import com.nutritrack.model.DietaryPreference;
import com.nutritrack.model.Food;
import com.nutritrack.model.HealthAnalysis;
import com.nutritrack.model.HealthProfile;
import com.nutritrack.model.MealCategory;
import com.nutritrack.model.WeeklyDietPlan;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

public class WeeklyDietPlanService {
    private static final String PLAN_RECIPE_VERSION = "2";

    private final DietPlanDao plans;
    private final FoodService foods;
    private final HealthProfileService healthProfiles;

    public WeeklyDietPlanService(DietPlanDao plans, FoodService foods, HealthProfileService healthProfiles) {
        this.plans = plans;
        this.foods = foods;
        this.healthProfiles = healthProfiles;
    }

    public WeeklyDietPlan current(long userId, LocalDate today) throws SQLException {
        HealthAnalysis analysis = healthProfiles.analysis(userId)
                .orElseThrow(() -> new IllegalArgumentException("Save your health profile to create a diet plan."));
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        String signature = profileSignature(analysis.profile());
        var existing = plans.findByUser(userId);
        if (existing.isPresent() && existing.get().weekStartDate().equals(weekStart)
                && existing.get().profileSignature().equals(signature)) {
            return existing.get();
        }
        return generateAndSave(userId, weekStart, analysis);
    }

    public WeeklyDietPlan regenerate(long userId, LocalDate today) throws SQLException {
        HealthAnalysis analysis = healthProfiles.analysis(userId)
                .orElseThrow(() -> new IllegalArgumentException("Save your health profile to create a diet plan."));
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return generateAndSave(userId, weekStart, analysis);
    }

    public boolean setCompleted(long userId, long mealId, boolean completed) throws SQLException {
        if (mealId <= 0) {
            throw new IllegalArgumentException("Planned meal ID must be positive.");
        }
        return plans.setCompleted(userId, mealId, completed);
    }

    private WeeklyDietPlan generateAndSave(long userId, LocalDate weekStart, HealthAnalysis analysis)
            throws SQLException {
        List<DietPlanMeal> meals = generate(analysis.profile(), analysis.recommendedTargets().calories(),
                weekStart, foods.all());
        WeeklyDietPlan plan = new WeeklyDietPlan(weekStart, profileSignature(analysis.profile()), meals);
        plans.replace(userId, weekStart, plan.profileSignature(), meals);
        return plans.findByUser(userId).orElseThrow(
                () -> new SQLException("The generated weekly diet plan could not be loaded."));
    }

    static List<DietPlanMeal> generate(HealthProfile profile, BigDecimal dailyCalories,
                                       LocalDate weekStart, List<Food> availableFoods) {
        List<Food> eligible = availableFoods.stream()
                .filter(food -> food.caloriesPer100g().signum() > 0)
                .filter(food -> allowedForPreference(food, profile.dietaryPreference()))
                .toList();
        if (eligible.isEmpty()) {
            throw new IllegalArgumentException("No suitable foods are available for this dietary preference.");
        }

        boolean vegan = profile.dietaryPreference() == DietaryPreference.VEGAN;
        boolean nonVegetarian = profile.dietaryPreference() == DietaryPreference.NON_VEGETARIAN;
        String milk = vegan ? "soy milk" : "milk";
        Food[][] breakfasts = {
                recipe(eligible, "oats", "Grains", milk, vegan ? "Beverages" : "Dairy"),
                recipe(eligible, "poha", "Grains"),
                recipe(eligible, "idli", "Grains", "sambar", "Vegetables"),
                recipe(eligible, "upma", "Grains"),
                nonVegetarian
                        ? recipe(eligible, "egg", "Protein", "whole wheat toast", "Grains")
                        : recipe(eligible, "besan chilla", "Grains"),
                recipe(eligible, "dalia", "Grains", milk, vegan ? "Beverages" : "Dairy"),
                recipe(eligible, "sprouts", "Vegetables", "whole wheat toast", "Grains")
        };
        Food[][] lunches = {
                recipe(eligible, "toor dal", "Grains", "rice, white", "Grains"),
                recipe(eligible, "roti", "Grains", "mixed vegetable sabzi", "Vegetables"),
                recipe(eligible, "rajma", "Grains", "rice, white", "Grains"),
                recipe(eligible, "chickpeas", "Grains", "roti", "Grains"),
                recipe(eligible, "toor dal", "Grains", "rice, brown", "Grains"),
                recipe(eligible, "roti", "Grains", "aloo gobi sabzi", "Vegetables"),
                nonVegetarian
                        ? recipe(eligible, "chicken", "Protein", "rice, white", "Grains")
                        : recipe(eligible, "chickpeas", "Grains", "rice, brown", "Grains")
        };
        Food[][] dinners = {
                vegan ? recipe(eligible, "roti", "Grains", "tofu", "Vegetables")
                        : recipe(eligible, "roti", "Grains", "paneer", "Dairy"),
                recipe(eligible, "toor dal", "Grains", "rice, white", "Grains"),
                vegan ? recipe(eligible, "roti", "Grains", "mixed vegetable sabzi", "Vegetables")
                        : recipe(eligible, "roti", "Grains", "curd", "Dairy"),
                recipe(eligible, "vegetable khichdi", "Grains"),
                vegan ? recipe(eligible, "tofu", "Vegetables", "roti", "Grains")
                        : recipe(eligible, "paneer", "Dairy", "roti", "Grains"),
                vegan ? recipe(eligible, "vegetable pulao", "Grains", "mixed vegetable sabzi", "Vegetables")
                        : recipe(eligible, "vegetable pulao", "Grains", "curd", "Dairy"),
                nonVegetarian
                        ? recipe(eligible, "fish", "Protein", "roti", "Grains")
                        : recipe(eligible, "roti", "Grains", "toor dal", "Grains")
        };
        List<Food> snackCandidates = eligible.stream()
                .filter(containsAny("apple", "banana", "orange", "guava", "mango", "papaya"))
                .toList();
        if (snackCandidates.isEmpty()) {
            snackCandidates = eligible.stream().filter(food -> food.category().equalsIgnoreCase("Fruits")).toList();
        }
        if (snackCandidates.isEmpty()) {
            throw new IllegalArgumentException("Add at least one fruit to your food library to create a meal plan.");
        }

        List<DietPlanMeal> meals = new ArrayList<>(28);
        for (int day = 0; day < 7; day++) {
            LocalDate date = weekStart.plusDays(day);
            meals.add(meal(date, MealCategory.BREAKFAST, breakfasts[day],
                    dailyCalories.multiply(new BigDecimal("0.25")), new BigDecimal("0.65")));
            meals.add(meal(date, MealCategory.LUNCH, lunches[day],
                    dailyCalories.multiply(new BigDecimal("0.35")), new BigDecimal("0.60")));
            meals.add(meal(date, MealCategory.DINNER, dinners[day],
                    dailyCalories.multiply(new BigDecimal("0.30")), new BigDecimal("0.60")));
            Food snack = snackCandidates.get(day % snackCandidates.size());
            meals.add(meal(date, MealCategory.SNACKS, new Food[]{snack},
                    dailyCalories.multiply(new BigDecimal("0.10")), BigDecimal.ONE));
        }
        return List.copyOf(meals);
    }

    private static Food[] recipe(List<Food> foods, String firstTerm, String firstFallback,
                                 String secondTerm, String secondFallback) {
        return new Food[]{food(foods, firstTerm, firstFallback), food(foods, secondTerm, secondFallback)};
    }

    private static Food[] recipe(List<Food> foods, String term, String fallback) {
        return new Food[]{food(foods, term, fallback)};
    }

    private static Food food(List<Food> foods, String term, String fallbackCategory) {
        return pick(foods, containsAny(term),
                candidate -> candidate.category().equalsIgnoreCase(fallbackCategory), 0);
    }

    private static DietPlanMeal meal(LocalDate date, MealCategory category, Food[] choices,
                                     BigDecimal calories, BigDecimal firstFoodShare) {
        List<DietPlanItem> items = new ArrayList<>(choices.length);
        for (int index = 0; index < choices.length; index++) {
            Food food = choices[index];
            BigDecimal share = choices.length == 1 || index == 0
                    ? firstFoodShare : BigDecimal.ONE.subtract(firstFoodShare);
            BigDecimal quantity = calories.multiply(share).multiply(BigDecimal.valueOf(100))
                    .divide(food.caloriesPer100g(), 1, RoundingMode.HALF_UP);
            items.add(new DietPlanItem(food, quantity));
        }
        return new DietPlanMeal(0, date, category, items, false);
    }

    private static Food pick(List<Food> foods, Predicate<Food> preferred, Predicate<Food> fallback, int offset) {
        List<Food> candidates = foods.stream().filter(preferred).toList();
        if (candidates.isEmpty()) {
            candidates = foods.stream().filter(fallback).toList();
        }
        if (candidates.isEmpty()) {
            candidates = foods;
        }
        return candidates.get(offset % candidates.size());
    }

    private static Predicate<Food> containsAny(String... terms) {
        return food -> {
            String name = food.name().toLowerCase(Locale.ROOT);
            for (String term : terms) {
                if (name.contains(term)) {
                    return true;
                }
            }
            return false;
        };
    }

    private static boolean allowedForPreference(Food food, DietaryPreference preference) {
        if (food.category().equalsIgnoreCase("Fast Food")) {
            return false;
        }
        String name = food.name().toLowerCase(Locale.ROOT);
        boolean animalProduct = food.category().equalsIgnoreCase("Protein")
                || containsAny("chicken", "fish", "mutton", "meat", "egg").test(food);
        if (preference == DietaryPreference.VEGETARIAN && animalProduct) {
            return false;
        }
        if (preference == DietaryPreference.VEGAN) {
            boolean plantMilk = name.contains("soy milk");
            boolean dairy = food.category().equalsIgnoreCase("Dairy")
                    || containsAny("curd", "paneer", "cheese", "yogurt", "butter", "ghee").test(food)
                    || (!plantMilk && name.contains("milk"));
            return !animalProduct && !dairy;
        }
        return true;
    }

    private String profileSignature(HealthProfile profile) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((PLAN_RECIPE_VERSION + "|" + profile)
                            .getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required to version personalized diet plans.", exception);
        }
    }
}
