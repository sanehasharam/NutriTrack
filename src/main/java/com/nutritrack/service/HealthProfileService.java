package com.nutritrack.service;

import com.nutritrack.dao.HealthProfileDao;
import com.nutritrack.model.HealthAnalysis;
import com.nutritrack.model.HealthProfile;
import com.nutritrack.model.NutritionTarget;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.Optional;

public class HealthProfileService {
    private static final BigDecimal FOUR = BigDecimal.valueOf(4);
    private static final BigDecimal NINE = BigDecimal.valueOf(9);
    private static final BigDecimal TEN = BigDecimal.TEN;
    private static final BigDecimal SIX_POINT_25 = new BigDecimal("6.25");
    private final HealthProfileDao profiles;

    public HealthProfileService(HealthProfileDao profiles) {
        this.profiles = profiles;
    }

    public Optional<HealthProfile> profile(long userId) throws SQLException {
        return profiles.findByUser(userId);
    }

    public void save(long userId, HealthProfile profile) throws SQLException {
        if (profile != null) {
            profile = normalize(profile);
        }
        validate(profile);
        profiles.save(userId, profile);
    }

    public Optional<HealthAnalysis> analysis(long userId) throws SQLException {
        return profiles.findByUser(userId).map(this::calculate);
    }

    public HealthAnalysis calculate(HealthProfile profile) {
        BigDecimal weight = profile.weightKg();
        BigDecimal heightMetres = profile.heightCm().movePointLeft(2);
        BigDecimal bmi = weight.divide(heightMetres.multiply(heightMetres), 1, RoundingMode.HALF_UP);
        BigDecimal sexAdjustment = profile.sex() == com.nutritrack.model.BiologicalSex.MALE
                ? BigDecimal.valueOf(5) : BigDecimal.valueOf(-161);
        BigDecimal bmr = weight.multiply(TEN)
                .add(profile.heightCm().multiply(SIX_POINT_25))
                .subtract(BigDecimal.valueOf(5L * profile.age()))
                .add(sexAdjustment).setScale(2, RoundingMode.HALF_UP);
        BigDecimal tdee = bmr.multiply(BigDecimal.valueOf(profile.activityLevel().multiplier()))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal calorieAdjustment = switch (profile.weightGoal()) {
            case WEIGHT_LOSS -> BigDecimal.valueOf(-500);
            case WEIGHT_GAIN -> BigDecimal.valueOf(300);
            case MUSCLE_GAIN -> BigDecimal.valueOf(200);
            case WEIGHT_MAINTENANCE -> BigDecimal.ZERO;
        };
        BigDecimal recommendedCalories = tdee.add(calorieAdjustment).max(bmr)
                .setScale(0, RoundingMode.HALF_UP);
        BigDecimal proteinMultiplier = profile.weightGoal() == com.nutritrack.model.WeightGoal.MUSCLE_GAIN
                ? new BigDecimal("2.0") : new BigDecimal("1.6");
        BigDecimal protein = weight.multiply(proteinMultiplier).setScale(1, RoundingMode.HALF_UP);
        BigDecimal fat = weight.multiply(new BigDecimal("0.8")).setScale(1, RoundingMode.HALF_UP);
        BigDecimal carbohydrates = recommendedCalories.subtract(protein.multiply(FOUR))
                .subtract(fat.multiply(NINE)).max(BigDecimal.ZERO).divide(FOUR, 1, RoundingMode.HALF_UP);
        NutritionTarget targets = new NutritionTarget(recommendedCalories, protein, carbohydrates, fat);
        return new HealthAnalysis(profile, bmi, bmiCategory(bmi), bmr, tdee, targets);
    }

    private String bmiCategory(BigDecimal bmi) {
        if (bmi.compareTo(new BigDecimal("18.5")) < 0) {
            return "Underweight";
        }
        if (bmi.compareTo(new BigDecimal("25")) < 0) {
            return "Normal weight";
        }
        if (bmi.compareTo(new BigDecimal("30")) < 0) {
            return "Overweight";
        }
        return "Obesity";
    }

    private HealthProfile normalize(HealthProfile profile) {
        return new HealthProfile(profile.age(), profile.sex(), scale(profile.heightCm()),
                scale(profile.weightKg()), profile.activityLevel(), profile.dietaryPreference(),
                profile.weightGoal(), profile.goalWeightKg() == null ? null : scale(profile.goalWeightKg()));
    }

    private BigDecimal scale(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    private void validate(HealthProfile profile) {
        if (profile == null || profile.sex() == null || profile.activityLevel() == null
                || profile.dietaryPreference() == null || profile.weightGoal() == null
                || profile.heightCm() == null || profile.weightKg() == null) {
            throw new IllegalArgumentException("Complete all required health profile fields.");
        }
        if (profile.age() < 18 || profile.age() > 120) {
            throw new IllegalArgumentException("Age must be between 18 and 120 for these adult estimates.");
        }
        if (profile.heightCm().compareTo(new BigDecimal("100")) < 0
                || profile.heightCm().compareTo(new BigDecimal("250")) > 0) {
            throw new IllegalArgumentException("Height must be between 100 and 250 cm.");
        }
        if (profile.weightKg().compareTo(BigDecimal.ONE) <= 0
                || profile.weightKg().compareTo(new BigDecimal("500")) > 0) {
            throw new IllegalArgumentException("Weight must be greater than 1 and no more than 500 kg.");
        }
        if (profile.goalWeightKg() != null && (profile.goalWeightKg().signum() <= 0
                || profile.goalWeightKg().compareTo(new BigDecimal("500")) > 0)) {
            throw new IllegalArgumentException("Goal weight must be greater than zero and no more than 500 kg.");
        }
        if ((profile.weightGoal() == com.nutritrack.model.WeightGoal.WEIGHT_LOSS
                || profile.weightGoal() == com.nutritrack.model.WeightGoal.WEIGHT_GAIN)
                && profile.goalWeightKg() == null) {
            throw new IllegalArgumentException("Enter a goal weight for weight loss or gain.");
        }
        if (profile.weightGoal() == com.nutritrack.model.WeightGoal.WEIGHT_LOSS
                && profile.goalWeightKg() != null
                && profile.goalWeightKg().compareTo(profile.weightKg()) >= 0) {
            throw new IllegalArgumentException("Goal weight must be below current weight for weight loss.");
        }
        if (profile.weightGoal() == com.nutritrack.model.WeightGoal.WEIGHT_GAIN
                && profile.goalWeightKg() != null
                && profile.goalWeightKg().compareTo(profile.weightKg()) <= 0) {
            throw new IllegalArgumentException("Goal weight must be above current weight for weight gain.");
        }
    }
}
