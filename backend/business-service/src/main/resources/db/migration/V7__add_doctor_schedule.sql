CREATE TABLE IF NOT EXISTS doctor_schedule (
  id BIGINT NOT NULL AUTO_INCREMENT,
  doctor_id BIGINT NOT NULL,
  schedule_date DATE NOT NULL,
  time_slot VARCHAR(64) NOT NULL,
  total_quota INT NOT NULL,
  left_quota INT NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_doctor_schedule_slot (doctor_id, schedule_date, time_slot),
  KEY idx_doctor_schedule_date (schedule_date),
  CONSTRAINT fk_doctor_schedule_doctor FOREIGN KEY (doctor_id) REFERENCES doctor (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
