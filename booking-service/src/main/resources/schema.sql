-- 每种资源只需一行，第一笔预约也能加锁。
CREATE TABLE IF NOT EXISTS booking_control (
    resource_id BIGINT PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS booking (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    resource_id BIGINT NOT NULL,
    resource_name VARCHAR(100) NOT NULL,
    type VARCHAR(16) NOT NULL,
    org_id BIGINT NOT NULL,
    start_time DATETIME NOT NULL,
    end_time DATETIME NOT NULL,
    deadline DATETIME NOT NULL,
    quantity INT,
    people INT,
    purpose VARCHAR(300) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    actual_start_time DATETIME(6),
    actual_end_time DATETIME(6),
    INDEX idx_resource (resource_id, status, end_time),
    INDEX idx_mine (user_id, id),
    INDEX idx_org (org_id, id)
);

CREATE TABLE IF NOT EXISTS booking_review (
    booking_id BIGINT PRIMARY KEY,
    reviewer_id BIGINT NOT NULL,
    approved BOOLEAN NOT NULL,
    reason VARCHAR(300),
    reviewed_at DATETIME(6) NOT NULL,
    FOREIGN KEY (booking_id) REFERENCES booking(id)
);
