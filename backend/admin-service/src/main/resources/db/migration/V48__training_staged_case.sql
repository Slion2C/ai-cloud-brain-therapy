-- 分阶段虚拟病人实训：问诊 → 开单 → 结果判断 → 对照。
-- 分阶段案例由一次挂号的问诊、检查、检验冻结而成，不保存患者、挂号或订单编号；
-- 附件复制到 training/ 前缀，原附件删除或变更不影响案例。旧的单检查案例保持不变。

ALTER TABLE training_case
  ADD COLUMN case_type VARCHAR(16) NOT NULL DEFAULT 'EXAM_FINDINGS',
  ADD COLUMN provenance_type VARCHAR(32) NULL,
  ADD COLUMN media_json LONGTEXT NULL,
  ADD COLUMN privacy_json LONGTEXT NULL,
  ADD COLUMN privacy_confirmed_by BIGINT NULL,
  ADD COLUMN privacy_confirmed_at DATETIME(6) NULL,
  MODIFY COLUMN source_order_id BIGINT NULL,
  MODIFY COLUMN source_task_id BIGINT NULL;

ALTER TABLE training_attempt
  ADD COLUMN current_stage INT NOT NULL DEFAULT 1;

CREATE TABLE training_case_stage (
  id BIGINT NOT NULL AUTO_INCREMENT,
  case_id BIGINT NOT NULL,
  stage_no INT NOT NULL,
  stage_type VARCHAR(16) NOT NULL,
  content_json LONGTEXT NOT NULL,
  key_json LONGTEXT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_training_case_stage (case_id, stage_no),
  CONSTRAINT fk_training_case_stage_case FOREIGN KEY (case_id) REFERENCES training_case(id)
);

CREATE TABLE training_stage_answer (
  id BIGINT NOT NULL AUTO_INCREMENT,
  attempt_id BIGINT NOT NULL,
  stage_no INT NOT NULL,
  answer_json LONGTEXT NOT NULL,
  score_json LONGTEXT NULL,
  saved_at DATETIME(6) NOT NULL,
  submitted_at DATETIME(6) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_training_stage_answer (attempt_id, stage_no),
  CONSTRAINT fk_training_stage_answer_attempt FOREIGN KEY (attempt_id) REFERENCES training_attempt(id)
);
