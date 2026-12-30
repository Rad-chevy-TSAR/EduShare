CREATE TABLE IF NOT EXISTS resource_category (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(64) NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS teaching_resource (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    type VARCHAR(16) NOT NULL,
    category_id BIGINT NOT NULL,
    org_id BIGINT NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    total_stock INT,
    capacity INT,
    open_time TIME,
    close_time TIME,
    FOREIGN KEY (category_id) REFERENCES resource_category(id),
    CHECK (
        (type = 'EQUIPMENT' AND total_stock IS NOT NULL AND total_stock > 0
            AND capacity IS NULL AND open_time IS NULL AND close_time IS NULL)
        OR
        (type = 'VENUE' AND total_stock IS NULL AND capacity IS NOT NULL AND capacity > 0
            AND open_time IS NOT NULL AND close_time IS NOT NULL AND open_time < close_time)
    )
);
