CREATE TABLE admin_insight (
  id VARCHAR(64) PRIMARY KEY,
  scene VARCHAR(32) NOT NULL,
  title VARCHAR(200) NOT NULL,
  evidence TEXT NOT NULL,
  action_path VARCHAR(160) NOT NULL,
  decision VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL
);
CREATE TABLE admin_management_task (
  id VARCHAR(64) PRIMARY KEY,
  insight_id VARCHAR(64) NOT NULL,
  title VARCHAR(200) NOT NULL,
  evidence TEXT NOT NULL,
  action_path VARCHAR(160) NOT NULL,
  owner_id BIGINT NOT NULL,
  owner_name VARCHAR(128) NOT NULL,
  due_date DATE NOT NULL,
  status VARCHAR(32) NOT NULL,
  result_note VARCHAR(2000) NOT NULL DEFAULT '',
  version BIGINT NOT NULL DEFAULT 0,
  created_by BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  UNIQUE KEY uk_admin_task_insight (insight_id)
);
CREATE TABLE admin_task_event (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  task_id VARCHAR(64) NOT NULL,
  actor_id BIGINT NOT NULL,
  state VARCHAR(32) NOT NULL,
  note VARCHAR(2000) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  INDEX idx_admin_task_event (task_id, id)
);
CREATE TABLE admin_ai_scene (
  scene VARCHAR(32) PRIMARY KEY,
  enabled BOOLEAN NOT NULL DEFAULT FALSE,
  instruction VARCHAR(2000) NOT NULL DEFAULT '',
  revision BIGINT NOT NULL DEFAULT 0,
  updated_by BIGINT NOT NULL,
  updated_at DATETIME(6) NOT NULL
);
