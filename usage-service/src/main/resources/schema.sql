CREATE TABLE IF NOT EXISTS usage_record (
    booking_id BIGINT PRIMARY KEY,
    resource_id BIGINT NOT NULL,
    resource_name VARCHAR(100) NOT NULL,
    type VARCHAR(16) NOT NULL,
    org_id BIGINT NOT NULL,
    end_time DATETIME NOT NULL,
    actual_start_time DATETIME(6) NOT NULL,
    actual_end_time DATETIME(6),
    INDEX idx_usage_org (org_id, actual_start_time),
    INDEX idx_usage_resource (resource_id)
);
