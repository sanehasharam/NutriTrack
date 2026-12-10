USE nutritrack;

CREATE TABLE IF NOT EXISTS water_intake (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    intake_ml DECIMAL(10, 2) NOT NULL,
    consumed_at DATETIME NOT NULL,
    CONSTRAINT fk_water_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_water_user_date (user_id, consumed_at)
);
