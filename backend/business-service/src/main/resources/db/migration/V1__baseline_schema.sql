CREATE TABLE IF NOT EXISTS department (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL,
  description VARCHAR(500),
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_department_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS patient (
  id BIGINT NOT NULL AUTO_INCREMENT,
  username VARCHAR(100) NOT NULL,
  password_hash VARCHAR(120) NOT NULL,
  name VARCHAR(100) NOT NULL,
  phone VARCHAR(32) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6),
  age INT,
  gender VARCHAR(20),
  allergy_history VARCHAR(1000),
  past_history VARCHAR(1000),
  current_medication VARCHAR(1000),
  updated_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_patient_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS patient_remember_password (
  id BIGINT NOT NULL AUTO_INCREMENT,
  patient_id BIGINT,
  device_id VARCHAR(128) NOT NULL,
  username VARCHAR(100) NOT NULL,
  encrypted_password VARCHAR(1000) NOT NULL,
  remember_enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6),
  updated_at DATETIME(6),
  expires_at DATETIME(6),
  last_used_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_patient_remember_device (device_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS patient_health_trend (
  id BIGINT NOT NULL AUTO_INCREMENT,
  patient_id BIGINT NOT NULL,
  record_date DATE NOT NULL,
  blood_pressure VARCHAR(64),
  heart_rate INT,
  blood_glucose DOUBLE,
  weight DOUBLE,
  summary VARCHAR(1000),
  created_at DATETIME(6),
  PRIMARY KEY (id),
  KEY idx_patient_health_trend_patient (patient_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS doctor (
  id BIGINT NOT NULL AUTO_INCREMENT,
  department_id BIGINT,
  name VARCHAR(100) NOT NULL,
  title VARCHAR(100),
  specialty VARCHAR(1000),
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6),
  PRIMARY KEY (id),
  KEY idx_doctor_department (department_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS doctor_account (
  id BIGINT NOT NULL AUTO_INCREMENT,
  username VARCHAR(100) NOT NULL,
  password_hash VARCHAR(120) NOT NULL,
  name VARCHAR(100) NOT NULL,
  role_id VARCHAR(50) NOT NULL,
  role_name VARCHAR(100) NOT NULL,
  department_name VARCHAR(100),
  title VARCHAR(100),
  linked_doctor_id BIGINT,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6),
  updated_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_doctor_account_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS admin_account (
  id BIGINT NOT NULL AUTO_INCREMENT,
  username VARCHAR(100) NOT NULL,
  password_hash VARCHAR(120) NOT NULL,
  name VARCHAR(100) NOT NULL,
  role_id VARCHAR(50) NOT NULL,
  role_name VARCHAR(100) NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6),
  updated_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_admin_account_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS registration (
  id BIGINT NOT NULL AUTO_INCREMENT,
  registration_no VARCHAR(64) NOT NULL,
  patient_id BIGINT NOT NULL,
  department_id BIGINT,
  doctor_id BIGINT,
  visit_date DATE NOT NULL,
  time_slot VARCHAR(64),
  symptom_description VARCHAR(1000),
  queue_no VARCHAR(32),
  queue_ahead_count INT,
  estimated_wait_minutes INT,
  estimated_start_time DATETIME(6),
  status VARCHAR(32) NOT NULL,
  payment_method VARCHAR(64),
  payment_status VARCHAR(32),
  fee_amount DECIMAL(10,2),
  floor VARCHAR(64),
  room VARCHAR(100),
  triage_result_id BIGINT,
  created_at DATETIME(6),
  updated_at DATETIME(6),
  cancelled_at DATETIME(6),
  called_at DATETIME(6),
  completed_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_registration_no (registration_no),
  KEY idx_registration_patient (patient_id),
  KEY idx_registration_doctor_date (doctor_id, visit_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS triage_session (
  id BIGINT NOT NULL AUTO_INCREMENT,
  session_id VARCHAR(100) NOT NULL,
  patient_id BIGINT NOT NULL,
  status VARCHAR(32) NOT NULL,
  started_at DATETIME(6),
  completed_at DATETIME(6),
  created_at DATETIME(6),
  updated_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_triage_session_id (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS triage_message (
  id BIGINT NOT NULL AUTO_INCREMENT,
  session_id BIGINT NOT NULL,
  patient_id BIGINT NOT NULL,
  role VARCHAR(32) NOT NULL,
  question_key VARCHAR(100),
  content TEXT,
  created_at DATETIME(6),
  PRIMARY KEY (id),
  KEY idx_triage_message_session (session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS triage_result (
  id BIGINT NOT NULL AUTO_INCREMENT,
  session_id BIGINT,
  patient_id BIGINT NOT NULL,
  symptom_description VARCHAR(2000),
  duration VARCHAR(255),
  age INT,
  gender VARCHAR(20),
  past_history VARCHAR(1000),
  allergy_history VARCHAR(1000),
  current_medication VARCHAR(1000),
  fever BOOLEAN,
  pain_level INT,
  recommended_department_id BIGINT,
  recommended_doctor_id BIGINT,
  recommended_department VARCHAR(100),
  risk_level VARCHAR(32),
  reason TEXT,
  suggestions_json TEXT,
  status VARCHAR(32),
  mock_used BOOLEAN,
  model_used BOOLEAN,
  rag_used BOOLEAN,
  created_at DATETIME(6),
  PRIMARY KEY (id),
  KEY idx_triage_result_patient (patient_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS consultation_record (
  id BIGINT NOT NULL AUTO_INCREMENT,
  registration_id BIGINT NOT NULL,
  patient_id BIGINT NOT NULL,
  doctor_id BIGINT,
  department_id BIGINT,
  chief_complaint TEXT,
  present_illness TEXT,
  past_history TEXT,
  physical_exam TEXT,
  initial_diagnosis TEXT,
  note TEXT,
  status VARCHAR(32),
  created_at DATETIME(6),
  updated_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_consultation_registration (registration_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS medical_record (
  id BIGINT NOT NULL AUTO_INCREMENT,
  patient_id BIGINT NOT NULL,
  doctor_id BIGINT,
  department_id BIGINT,
  registration_id BIGINT,
  chief_complaint TEXT,
  present_illness TEXT,
  past_history TEXT,
  physical_exam TEXT,
  diagnosis TEXT,
  treatment_advice TEXT,
  ai_generated BOOLEAN,
  doctor_confirmed BOOLEAN,
  visit_time DATETIME(6),
  created_at DATETIME(6),
  PRIMARY KEY (id),
  KEY idx_medical_record_patient (patient_id),
  KEY idx_medical_record_registration (registration_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS prescription (
  id BIGINT NOT NULL AUTO_INCREMENT,
  patient_id BIGINT NOT NULL,
  doctor_id BIGINT,
  department_id BIGINT,
  registration_id BIGINT,
  prescription_no VARCHAR(64) NOT NULL,
  diagnosis TEXT,
  review_risk_level VARCHAR(32),
  review_result TEXT,
  review_suggestion TEXT,
  status VARCHAR(32),
  created_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_prescription_no (prescription_no),
  KEY idx_prescription_patient (patient_id),
  KEY idx_prescription_registration (registration_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS prescription_item (
  id BIGINT NOT NULL AUTO_INCREMENT,
  prescription_id BIGINT NOT NULL,
  drug_name VARCHAR(255) NOT NULL,
  specification VARCHAR(255),
  dosage VARCHAR(255),
  frequency VARCHAR(255),
  usage_method VARCHAR(255),
  quantity VARCHAR(64),
  notes VARCHAR(1000),
  PRIMARY KEY (id),
  KEY idx_prescription_item_prescription (prescription_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exam_item (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL,
  category VARCHAR(100),
  description VARCHAR(1000),
  body_part VARCHAR(100),
  price DECIMAL(10,2),
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_exam_item_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS lab_item (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(100) NOT NULL,
  category VARCHAR(100),
  description VARCHAR(1000),
  sample_type VARCHAR(100),
  price DECIMAL(10,2),
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_lab_item_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exam_order (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_no VARCHAR(64) NOT NULL,
  patient_id BIGINT NOT NULL,
  doctor_id BIGINT,
  department_id BIGINT,
  registration_id BIGINT,
  exam_item_id BIGINT,
  clinical_diagnosis TEXT,
  purpose TEXT,
  remark TEXT,
  status VARCHAR(32) NOT NULL,
  created_at DATETIME(6),
  updated_at DATETIME(6),
  completed_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_exam_order_no (order_no),
  KEY idx_exam_order_patient (patient_id),
  KEY idx_exam_order_registration (registration_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS lab_order (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_no VARCHAR(64) NOT NULL,
  patient_id BIGINT NOT NULL,
  doctor_id BIGINT,
  department_id BIGINT,
  registration_id BIGINT,
  lab_item_id BIGINT,
  clinical_diagnosis TEXT,
  purpose TEXT,
  remark TEXT,
  status VARCHAR(32) NOT NULL,
  created_at DATETIME(6),
  updated_at DATETIME(6),
  completed_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_lab_order_no (order_no),
  KEY idx_lab_order_patient (patient_id),
  KEY idx_lab_order_registration (registration_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS exam_result (
  id BIGINT NOT NULL AUTO_INCREMENT,
  patient_id BIGINT NOT NULL,
  doctor_id BIGINT,
  department_id BIGINT,
  registration_id BIGINT,
  exam_order_id BIGINT,
  exam_no VARCHAR(64),
  exam_item VARCHAR(255),
  exam_type VARCHAR(100),
  exam_time DATETIME(6),
  summary TEXT,
  abnormal_flags TEXT,
  doctor_interpretation TEXT,
  ai_interpretation TEXT,
  source VARCHAR(100),
  created_at DATETIME(6),
  PRIMARY KEY (id),
  KEY idx_exam_result_patient (patient_id),
  KEY idx_exam_result_order (exam_order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS lab_result (
  id BIGINT NOT NULL AUTO_INCREMENT,
  lab_no VARCHAR(64),
  patient_id BIGINT NOT NULL,
  doctor_id BIGINT,
  department_id BIGINT,
  registration_id BIGINT,
  lab_order_id BIGINT,
  lab_item_name VARCHAR(255),
  sample_type VARCHAR(100),
  result_summary TEXT,
  abnormal_flags TEXT,
  doctor_interpretation TEXT,
  ai_interpretation TEXT,
  source VARCHAR(100),
  created_at DATETIME(6),
  PRIMARY KEY (id),
  KEY idx_lab_result_patient (patient_id),
  KEY idx_lab_result_order (lab_order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS pharmacy_inventory (
  id BIGINT NOT NULL AUTO_INCREMENT,
  drug_name VARCHAR(255) NOT NULL,
  specification VARCHAR(255),
  stock_quantity INT NOT NULL DEFAULT 0,
  warning_threshold INT NOT NULL DEFAULT 0,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6),
  updated_at DATETIME(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_pharmacy_inventory_drug (drug_name, specification)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS pharmacy_transaction (
  id BIGINT NOT NULL AUTO_INCREMENT,
  prescription_id BIGINT,
  patient_id BIGINT,
  operator_account_id BIGINT,
  transaction_type VARCHAR(32) NOT NULL,
  drug_name VARCHAR(255),
  specification VARCHAR(255),
  quantity INT,
  before_stock INT,
  after_stock INT,
  remark TEXT,
  created_at DATETIME(6),
  PRIMARY KEY (id),
  KEY idx_pharmacy_transaction_prescription (prescription_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rag_knowledge (
  id BIGINT NOT NULL AUTO_INCREMENT,
  scene VARCHAR(100),
  primary_keyword VARCHAR(255),
  synonyms_json TEXT,
  title VARCHAR(255),
  content TEXT,
  department_name VARCHAR(100),
  risk_level VARCHAR(32),
  priority INT,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  vector_id VARCHAR(255),
  vector_synced BOOLEAN NOT NULL DEFAULT FALSE,
  vector_synced_at DATETIME(6),
  created_at DATETIME(6),
  PRIMARY KEY (id),
  KEY idx_rag_knowledge_scene (scene)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rag_document (
  id BIGINT NOT NULL AUTO_INCREMENT,
  title VARCHAR(128) NOT NULL,
  doc_type VARCHAR(64) NOT NULL,
  source VARCHAR(255),
  version VARCHAR(32) NOT NULL DEFAULT 'v1',
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rag_chunk (
  id BIGINT NOT NULL AUTO_INCREMENT,
  document_id BIGINT,
  content TEXT NOT NULL,
  keywords VARCHAR(500),
  scene VARCHAR(64) NOT NULL,
  vector_id VARCHAR(128),
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_rag_chunk_document (document_id),
  KEY idx_rag_chunk_scene (scene)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ai_prompt_template (
  id BIGINT NOT NULL AUTO_INCREMENT,
  scene VARCHAR(64) NOT NULL,
  name VARCHAR(128) NOT NULL,
  template_content TEXT NOT NULL,
  version VARCHAR(32) NOT NULL DEFAULT 'v1',
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_ai_prompt_scene (scene)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ai_call_log (
  id BIGINT NOT NULL AUTO_INCREMENT,
  scene VARCHAR(64) NOT NULL,
  model VARCHAR(128),
  model_used BOOLEAN NOT NULL DEFAULT FALSE,
  mock_used BOOLEAN NOT NULL DEFAULT FALSE,
  rag_used BOOLEAN NOT NULL DEFAULT FALSE,
  request_summary TEXT,
  response_summary TEXT,
  error_message VARCHAR(500),
  duration_millis BIGINT,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_ai_call_log_scene (scene)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS notification_message (
  id BIGINT NOT NULL AUTO_INCREMENT,
  receiver_type VARCHAR(32) NOT NULL,
  receiver_id BIGINT NOT NULL,
  message_type VARCHAR(64) NOT NULL,
  title VARCHAR(128) NOT NULL,
  content TEXT,
  status VARCHAR(32) NOT NULL DEFAULT 'UNREAD',
  created_at DATETIME(6) NOT NULL,
  read_at DATETIME(6),
  PRIMARY KEY (id),
  KEY idx_notification_receiver (receiver_type, receiver_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;