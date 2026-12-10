USE nutritrack;

CREATE TABLE IF NOT EXISTS weekly_diet_meal_logs (
    meal_id BIGINT NOT NULL,
    consumption_id BIGINT NOT NULL,
    PRIMARY KEY (meal_id, consumption_id),
    UNIQUE KEY uq_weekly_diet_meal_log_consumption (consumption_id),
    CONSTRAINT fk_weekly_diet_meal_logs_meal
        FOREIGN KEY (meal_id) REFERENCES weekly_diet_meals(id) ON DELETE CASCADE,
    CONSTRAINT fk_weekly_diet_meal_logs_consumption
        FOREIGN KEY (consumption_id) REFERENCES consumption_logs(id) ON DELETE CASCADE
);
