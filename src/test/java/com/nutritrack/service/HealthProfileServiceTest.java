package com.nutritrack.service;

import com.nutritrack.dao.HealthProfileDao;
import com.nutritrack.model.ActivityLevel;
import com.nutritrack.model.BiologicalSex;
import com.nutritrack.model.DietaryPreference;
import com.nutritrack.model.HealthProfile;
import com.nutritrack.model.WeightGoal;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HealthProfileServiceTest {
    @Test
    void calculatesBmiBmrTdeeAndMaintenanceTargets() {
        HealthProfileService service = new HealthProfileService(new HealthProfileDao(null));
        HealthProfile profile = new HealthProfile(30, BiologicalSex.MALE, new BigDecimal("175"),
                new BigDecimal("70"), ActivityLevel.MODERATE, DietaryPreference.NON_VEGETARIAN,
                WeightGoal.WEIGHT_MAINTENANCE, null);

        var result = service.calculate(profile);

        assertEquals(new BigDecimal("22.9"), result.bmi());
        assertEquals("Normal weight", result.bmiCategory());
        assertEquals(new BigDecimal("1648.75"), result.bmrCalories());
        assertEquals(new BigDecimal("2555.56"), result.tdeeCalories());
        assertEquals(new BigDecimal("2556"), result.recommendedTargets().calories());
        assertEquals(new BigDecimal("112.0"), result.recommendedTargets().protein());
    }

    @Test
    void lossAndGainGoalsAdjustTheEstimatedDailyCalories() {
        HealthProfileService service = new HealthProfileService(new HealthProfileDao(null));
        HealthProfile base = new HealthProfile(30, BiologicalSex.FEMALE, new BigDecimal("165"),
                new BigDecimal("65"), ActivityLevel.LIGHT, DietaryPreference.VEGETARIAN,
                WeightGoal.WEIGHT_LOSS, new BigDecimal("60"));

        var loss = service.calculate(base);
        var gain = service.calculate(new HealthProfile(base.age(), base.sex(), base.heightCm(), base.weightKg(),
                base.activityLevel(), base.dietaryPreference(), WeightGoal.WEIGHT_GAIN, new BigDecimal("70")));

        assertEquals(new BigDecimal("-500"), loss.recommendedTargets().calories()
                .subtract(loss.tdeeCalories()).setScale(0, RoundingMode.HALF_UP));
        assertEquals(new BigDecimal("300"), gain.recommendedTargets().calories()
                .subtract(gain.tdeeCalories()).setScale(0, RoundingMode.HALF_UP));
    }

    @Test
    void muscleGainUsesHigherProteinAndAControlledCalorieSurplus() {
        HealthProfileService service = new HealthProfileService(new HealthProfileDao(null));
        HealthProfile profile = new HealthProfile(30, BiologicalSex.MALE, new BigDecimal("175"),
                new BigDecimal("70"), ActivityLevel.MODERATE, DietaryPreference.VEGETARIAN,
                WeightGoal.MUSCLE_GAIN, null);

        var result = service.calculate(profile);

        assertEquals(new BigDecimal("140.0"), result.recommendedTargets().protein());
        assertEquals(new BigDecimal("200"), result.recommendedTargets().calories()
                .subtract(result.tdeeCalories()).setScale(0, RoundingMode.HALF_UP));
    }

    @Test
    void rejectsUnsupportedAgeAndMissingWeightGoalTarget() {
        HealthProfileService service = new HealthProfileService(new HealthProfileDao(null));
        HealthProfile valid = new HealthProfile(30, BiologicalSex.FEMALE, new BigDecimal("165"),
                new BigDecimal("65"), ActivityLevel.LIGHT, DietaryPreference.VEGETARIAN,
                WeightGoal.WEIGHT_MAINTENANCE, null);
        HealthProfile underage = new HealthProfile(17, valid.sex(), valid.heightCm(), valid.weightKg(),
                valid.activityLevel(), valid.dietaryPreference(), valid.weightGoal(), null);
        HealthProfile missingGoal = new HealthProfile(30, valid.sex(), valid.heightCm(), valid.weightKg(),
                valid.activityLevel(), valid.dietaryPreference(), WeightGoal.WEIGHT_LOSS, null);
        HealthProfile reversedGoal = new HealthProfile(30, valid.sex(), valid.heightCm(), valid.weightKg(),
                valid.activityLevel(), valid.dietaryPreference(), WeightGoal.WEIGHT_LOSS, new BigDecimal("70"));

        assertThrows(IllegalArgumentException.class, () -> service.save(1, underage));
        assertThrows(IllegalArgumentException.class, () -> service.save(1, missingGoal));
        assertThrows(IllegalArgumentException.class, () -> service.save(1, reversedGoal));
    }
}
