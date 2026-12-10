USE nutritrack;

CREATE TABLE IF NOT EXISTS daily_water_targets (
    user_id BIGINT PRIMARY KEY,
    target_ml DECIMAL(10, 2) NOT NULL,
    CONSTRAINT fk_water_targets_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS report_imports (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    content_hash CHAR(64) NOT NULL,
    source_name VARCHAR(255) NOT NULL,
    records_imported INT NOT NULL,
    imported_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_report_imports_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    UNIQUE KEY uq_report_import_user_hash (user_id, content_hash)
);

ALTER TABLE consumption_logs
    ADD COLUMN report_import_id BIGINT NULL,
    ADD CONSTRAINT fk_logs_report_import FOREIGN KEY (report_import_id) REFERENCES report_imports(id),
    ADD INDEX idx_logs_report_import (report_import_id);
