USE nutritrack;

CREATE TABLE IF NOT EXISTS health_profiles (
    user_id BIGINT PRIMARY KEY,
    age SMALLINT NOT NULL,
    sex VARCHAR(10) NOT NULL,
    height_cm DECIMAL(6, 2) NOT NULL,
    weight_kg DECIMAL(6, 2) NOT NULL,
    activity_level VARCHAR(20) NOT NULL,
    dietary_preference VARCHAR(20) NOT NULL,
    weight_goal VARCHAR(30) NOT NULL,
    goal_weight_kg DECIMAL(6, 2),
    CONSTRAINT fk_health_profiles_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS weight_history (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    weight_kg DECIMAL(6, 2) NOT NULL,
    recorded_at DATETIME NOT NULL,
    CONSTRAINT fk_weight_history_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_weight_history_user_date (user_id, recorded_at)
);
