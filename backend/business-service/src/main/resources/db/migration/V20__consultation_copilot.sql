SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS copilot_session (
  id BIGINT NOT NULL AUTO_INCREMENT,
  session_id VARCHAR(100) NOT NULL,
  registration_id BIGINT NOT NULL,
  patient_id BIGINT NOT NULL,
  doctor_id BIGINT NOT NULL,
  version BIGINT NOT NULL DEFAULT 1,
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  updated_at DATETIME(6) NOT NULL,
  completed_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_copilot_session_id (session_id),
  UNIQUE KEY uk_copilot_registration (registration_id),
  KEY idx_copilot_patient (patient_id),
  KEY idx_copilot_doctor (doctor_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS copilot_transcript_segment (
  id BIGINT NOT NULL AUTO_INCREMENT,
  session_id BIGINT NOT NULL,
  public_id VARCHAR(100) NOT NULL,
  sequence_no INT NOT NULL,
  speaker VARCHAR(20) NOT NULL,
  text TEXT NOT NULL,
  source VARCHAR(20) NOT NULL,
  confidence DECIMAL(6,5),
  start_ms BIGINT,
  end_ms BIGINT,
  edited BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_copilot_segment_public (public_id),
  KEY idx_copilot_segment_session (session_id, sequence_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS copilot_draft (
  id BIGINT NOT NULL AUTO_INCREMENT,
  public_id VARCHAR(100) NOT NULL,
  session_id BIGINT NOT NULL,
  version BIGINT NOT NULL,
  status VARCHAR(20) NOT NULL,
  sections_json TEXT NOT NULL,
  missing_fields_json TEXT,
  source_refs_json TEXT,
  model_used BOOLEAN NOT NULL DEFAULT FALSE,
  mock_used BOOLEAN NOT NULL DEFAULT FALSE,
  error_message VARCHAR(500),
  generated_at DATETIME(6) NOT NULL,
  confirmed_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_copilot_draft_public (public_id),
  KEY idx_copilot_draft_session (session_id, version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS copilot_alert (
  id BIGINT NOT NULL AUTO_INCREMENT,
  public_id VARCHAR(100) NOT NULL,
  session_id BIGINT NOT NULL,
  severity VARCHAR(20) NOT NULL,
  kind VARCHAR(100) NOT NULL,
  message TEXT NOT NULL,
  source_refs_json TEXT,
  acknowledged BOOLEAN NOT NULL DEFAULT FALSE,
  acknowledged_by BIGINT,
  acknowledged_at DATETIME(6),
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_copilot_alert_public (public_id),
  KEY idx_copilot_alert_session (session_id, acknowledged)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS copilot_action (
  id BIGINT NOT NULL AUTO_INCREMENT,
  public_id VARCHAR(100) NOT NULL,
  session_id BIGINT NOT NULL,
  action_type VARCHAR(40) NOT NULL,
  label VARCHAR(255) NOT NULL,
  detail TEXT,
  state VARCHAR(20) NOT NULL DEFAULT 'SUGGESTED',
  source_refs_json TEXT,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_copilot_action_public (public_id),
  KEY idx_copilot_action_session (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS copilot_audit_log (
  id BIGINT NOT NULL AUTO_INCREMENT,
  session_id BIGINT NOT NULL,
  registration_id BIGINT NOT NULL,
  doctor_id BIGINT NOT NULL,
  action VARCHAR(50) NOT NULL,
  payload_json TEXT,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_copilot_audit_session (session_id, created_at),
  KEY idx_copilot_audit_registration (registration_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
