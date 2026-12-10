USE nutritrack;

CREATE TABLE IF NOT EXISTS weekly_diet_plans (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL UNIQUE,
    week_start_date DATE NOT NULL,
    profile_signature CHAR(64) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_weekly_diet_plans_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS weekly_diet_meals (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    plan_id BIGINT NOT NULL,
    meal_date DATE NOT NULL,
    meal_category ENUM('BREAKFAST', 'LUNCH', 'DINNER', 'SNACKS') NOT NULL,
    completed BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_weekly_diet_meals_plan FOREIGN KEY (plan_id) REFERENCES weekly_diet_plans(id) ON DELETE CASCADE,
    UNIQUE KEY uq_weekly_diet_meal (plan_id, meal_date, meal_category),
    INDEX idx_weekly_diet_meals_date (plan_id, meal_date)
);

CREATE TABLE IF NOT EXISTS weekly_diet_items (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    meal_id BIGINT NOT NULL,
    food_id BIGINT NOT NULL,
    quantity_grams DECIMAL(10, 2) NOT NULL,
    CONSTRAINT fk_weekly_diet_items_meal FOREIGN KEY (meal_id) REFERENCES weekly_diet_meals(id) ON DELETE CASCADE,
    CONSTRAINT fk_weekly_diet_items_food FOREIGN KEY (food_id) REFERENCES foods(id),
    INDEX idx_weekly_diet_items_meal (meal_id)
);
