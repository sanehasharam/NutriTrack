package com.nutritrack.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailyAnalytics(
        LocalDate date,
        BigDecimal calories,
        BigDecimal protein,
        BigDecimal carbohydrates,
        BigDecimal fat,
        BigDecimal waterMl
) {
}
