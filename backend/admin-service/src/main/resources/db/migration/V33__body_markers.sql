CREATE TABLE body_marker (
  id BIGINT NOT NULL AUTO_INCREMENT,
  registration_id BIGINT NOT NULL,
  source VARCHAR(16) NOT NULL,
  marker_type VARCHAR(16) NOT NULL,
  status VARCHAR(24) NOT NULL,
  anatomy_id VARCHAR(80) NOT NULL,
  anatomy_label VARCHAR(120) NOT NULL,
  side VARCHAR(16) NOT NULL DEFAULT 'NONE',
  surface VARCHAR(16) NOT NULL DEFAULT 'NONE',
  layer VARCHAR(16) NOT NULL DEFAULT 'NONE',
  description VARCHAR(2000) NOT NULL,
  severity VARCHAR(32) NULL,
  onset VARCHAR(120) NULL,
  doctor_note VARCHAR(2000) NULL,
  return_reason VARCHAR(1000) NULL,
  created_by BIGINT NULL,
  reviewed_by BIGINT NULL,
  model_version VARCHAR(64) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  reviewed_at DATETIME(6) NULL,
  PRIMARY KEY (id),
  INDEX idx_body_marker_registration_status (registration_id, status),
  INDEX idx_body_marker_registration_created (registration_id, created_at)
);

CREATE TABLE body_marker_audit (
  id BIGINT NOT NULL AUTO_INCREMENT,
  marker_id BIGINT NOT NULL,
  action VARCHAR(24) NOT NULL,
  actor_type VARCHAR(16) NOT NULL,
  actor_id BIGINT NULL,
  snapshot_json JSON NOT NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_body_marker_audit_marker (marker_id, created_at)
);
