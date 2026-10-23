-- 实训模式：案例快照、学生作答、逐条答案、过程事件、场次邀请码。
-- JSON 列沿用 exam_ai_task 的 LONGTEXT 写法，由服务端序列化和校验。

CREATE TABLE training_case (
  id BIGINT NOT NULL AUTO_INCREMENT,
  case_code VARCHAR(32) NOT NULL,
  title VARCHAR(128) NOT NULL,
  profile VARCHAR(32) NOT NULL,
  category VARCHAR(16) NOT NULL,
  scenario_id VARCHAR(32) NULL,
  source_order_id BIGINT NOT NULL,
  source_task_id BIGINT NOT NULL,
  source_version INT NOT NULL,
  sources_json LONGTEXT NOT NULL,
  ai_findings_json LONGTEXT NOT NULL,
  ai_quality_json LONGTEXT NOT NULL,
  teacher_findings_json LONGTEXT NOT NULL,
  answer_key_json LONGTEXT NOT NULL,
  disagreement_note TEXT NULL,
  provenance VARCHAR(500) NOT NULL,
  derivation_note VARCHAR(500) NULL,
  status VARCHAR(16) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_by BIGINT NOT NULL,
  published_by BIGINT NULL,
  published_at DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_training_case_code (case_code),
  INDEX idx_training_case_status (status, sort_order)
);

CREATE TABLE training_attempt (
  id BIGINT NOT NULL AUTO_INCREMENT,
  case_id BIGINT NOT NULL,
  student_id BIGINT NOT NULL,
  status VARCHAR(16) NOT NULL,
  started_at DATETIME(6) NOT NULL,
  submitted_at DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_training_attempt_case_student (case_id, student_id),
  INDEX idx_training_attempt_student (student_id),
  CONSTRAINT fk_training_attempt_case FOREIGN KEY (case_id) REFERENCES training_case(id)
);

CREATE TABLE training_answer (
  id BIGINT NOT NULL AUTO_INCREMENT,
  attempt_id BIGINT NOT NULL,
  finding_index INT NOT NULL,
  decision VARCHAR(8) NOT NULL,
  reasons_json LONGTEXT NOT NULL,
  note VARCHAR(200) NULL,
  answered_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_training_answer_attempt_index (attempt_id, finding_index),
  CONSTRAINT fk_training_answer_attempt FOREIGN KEY (attempt_id) REFERENCES training_attempt(id)
);

CREATE TABLE training_event (
  id BIGINT NOT NULL AUTO_INCREMENT,
  attempt_id BIGINT NULL,
  case_id BIGINT NOT NULL,
  student_id BIGINT NOT NULL,
  event_type VARCHAR(24) NOT NULL,
  finding_index INT NULL,
  payload_json LONGTEXT NULL,
  client_time DATETIME(6) NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_training_event_case_created (case_id, created_at),
  INDEX idx_training_event_student_created (student_id, created_at),
  INDEX idx_training_event_attempt_type (attempt_id, event_type)
);

CREATE TABLE training_invite (
  id BIGINT NOT NULL AUTO_INCREMENT,
  code_hash VARCHAR(64) NOT NULL,
  label VARCHAR(64) NOT NULL,
  max_uses INT NOT NULL,
  used_count INT NOT NULL DEFAULT 0,
  expires_at DATETIME(6) NOT NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  created_by BIGINT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_training_invite_code_hash (code_hash)
);

ALTER TABLE doctor_account ADD COLUMN training_invite_id BIGINT NULL;
