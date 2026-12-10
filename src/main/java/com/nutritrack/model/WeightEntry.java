package com.nutritrack.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record WeightEntry(LocalDate date, BigDecimal weightKg) {
}
