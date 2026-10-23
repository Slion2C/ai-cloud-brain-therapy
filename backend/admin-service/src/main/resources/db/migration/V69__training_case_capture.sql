-- 真实就诊一键采集任务与受限来源时间线。只保存内部关联和脱敏摘要，不保存患者身份文本。
CREATE TABLE training_case_capture_job (
  id BIGINT NOT NULL AUTO_INCREMENT,
  registration_id BIGINT NOT NULL,
  -- Internal consent/source association. This is never included in teacher or student DTOs.
  patient_id BIGINT NULL,
  doctor_account_id BIGINT NOT NULL,
  status VARCHAR(24) NOT NULL,
  current_stage VARCHAR(64) NULL,
  progress INT NOT NULL DEFAULT 0,
  failure_reason VARCHAR(1000) NULL,
  case_id BIGINT NULL,
  source_version_hash VARCHAR(64) NULL,
  timeline_json LONGTEXT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_capture_doctor_status (doctor_account_id,status,created_at),
  KEY idx_capture_registration_status (registration_id,status),
  CONSTRAINT fk_capture_job_case FOREIGN KEY (case_id) REFERENCES training_case(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='真实就诊实训采集任务';

CREATE TABLE training_case_capture_event (
  id BIGINT NOT NULL AUTO_INCREMENT,
  job_id BIGINT NOT NULL,
  event_type VARCHAR(32) NOT NULL,
  status VARCHAR(24) NOT NULL,
  source_count INT NOT NULL DEFAULT 0,
  version_hash VARCHAR(64) NULL,
  summary TEXT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_capture_event_job (job_id,event_type),
  CONSTRAINT fk_capture_event_job FOREIGN KEY (job_id) REFERENCES training_case_capture_job(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='真实就诊实训内部时间线';
