CREATE TABLE IF NOT EXISTS organization (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(50) NOT NULL UNIQUE,
  parent_id BIGINT,
  FOREIGN KEY (parent_id) REFERENCES organization(id)
);
CREATE TABLE IF NOT EXISTS edu_user (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(50) NOT NULL,
  role VARCHAR(20) NOT NULL,
  org_id BIGINT NOT NULL,
  enabled BOOLEAN NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  FOREIGN KEY (org_id) REFERENCES organization(id)
);
CREATE TABLE IF NOT EXISTS login_session (
  token_hash CHAR(64) PRIMARY KEY,
  user_id BIGINT NOT NULL,
  expires_at BIGINT NOT NULL,
  FOREIGN KEY (user_id) REFERENCES edu_user(id)
);
