package com.nutritrack.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record WaterIntake(long id, BigDecimal millilitres, LocalDateTime consumedAt) {
}
