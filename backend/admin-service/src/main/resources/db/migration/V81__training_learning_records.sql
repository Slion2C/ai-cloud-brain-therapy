CREATE TABLE training_reasoning_record (
  id BIGINT NOT NULL AUTO_INCREMENT,
  attempt_id BIGINT NOT NULL,
  stage_no INT NOT NULL,
  source_hash VARCHAR(64) NOT NULL,
  sources_json LONGTEXT NOT NULL,
  document_json LONGTEXT NOT NULL,
  confirmed BOOLEAN NOT NULL DEFAULT FALSE,
  ai_generated BOOLEAN NOT NULL DEFAULT FALSE,
  frozen_at DATETIME(6) NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_reasoning_attempt_stage (attempt_id, stage_no),
  CONSTRAINT fk_reasoning_attempt FOREIGN KEY (attempt_id) REFERENCES training_attempt(id)
);

CREATE TABLE training_learning_revision (
  id BIGINT NOT NULL AUTO_INCREMENT,
  attempt_id BIGINT NOT NULL,
  draft_token VARCHAR(36) NOT NULL,
  version_no INT NULL,
  summary LONGTEXT NOT NULL,
  change_reason VARCHAR(1000) NOT NULL,
  reasoning_json LONGTEXT NOT NULL,
  reasoning_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
  reasoning_generated BOOLEAN NOT NULL DEFAULT FALSE,
  source_hash VARCHAR(64) NOT NULL,
  review_hash VARCHAR(64) NULL,
  review_json LONGTEXT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  submitted_at DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_revision_token (attempt_id, draft_token),
  UNIQUE KEY uk_revision_version (attempt_id, version_no),
  CONSTRAINT fk_learning_revision_attempt FOREIGN KEY (attempt_id) REFERENCES training_attempt(id)
);
