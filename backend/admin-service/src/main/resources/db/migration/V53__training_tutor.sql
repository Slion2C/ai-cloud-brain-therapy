-- 实训 AI 助教：提交后讲解与追问、学习报告。AI 不参与计分；内容只由冻结题目数据和学生本人作答生成，不含身份信息。
-- 自由问诊不建新表：每次提问写 training_event（FREE_QUESTION），每次模型调用写 training_event（AI_CALL）用于限额与统计。

CREATE TABLE training_ai_note (
  id BIGINT NOT NULL AUTO_INCREMENT,
  attempt_id BIGINT NOT NULL,
  student_id BIGINT NOT NULL,
  case_id BIGINT NOT NULL,
  stage_no INT NOT NULL COMMENT '单题型为 0',
  kind VARCHAR(16) NOT NULL COMMENT 'EXPLAIN / FOLLOW_UP',
  question VARCHAR(400) NULL,
  content_json LONGTEXT NOT NULL,
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_training_ai_note_attempt_stage (attempt_id, stage_no),
  INDEX idx_training_ai_note_student_created (student_id, created_at)
);

CREATE TABLE training_ai_report (
  id BIGINT NOT NULL AUTO_INCREMENT,
  student_id BIGINT NOT NULL,
  content_json LONGTEXT NOT NULL,
  stats_json LONGTEXT NOT NULL,
  submitted_count INT NOT NULL COMMENT '生成时已提交的作答数',
  created_at DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  INDEX idx_training_ai_report_student_created (student_id, created_at)
);
