-- 处方审核药品知识库：由药师依据药品说明书和医院处方集录入，系统不预置剂量、禁忌或相互作用，也不由 AI 生成。
-- 处方审核先按这里的规则判断（只会提高风险等级），模型只负责解释，不得自行给出剂量。

CREATE TABLE drug_knowledge (
  id BIGINT NOT NULL AUTO_INCREMENT,
  generic_name VARCHAR(128) NOT NULL COMMENT '通用名，如 阿莫西林',
  aliases VARCHAR(512) NULL COMMENT '商品名、处方常用写法，逗号分隔；处方药名包含任一名称即匹配',
  drug_class VARCHAR(64) NULL COMMENT '药物类别，如 青霉素类、NSAIDs；相互作用和过敏可按类别匹配',
  atc_code VARCHAR(16) NULL COMMENT 'WHO ATC 编码',
  nhsa_code VARCHAR(32) NULL COMMENT '国家医保药品编码',
  dose_unit VARCHAR(16) NULL COMMENT '剂量单位，如 mg、g；处方剂量单位不同不比较',
  max_single_dose DECIMAL(12,4) NULL COMMENT '成人单次最大剂量',
  max_daily_dose DECIMAL(12,4) NULL COMMENT '成人每日最大剂量',
  contraindications TEXT NULL COMMENT '禁忌，逐条以分号分隔，与诊断或既往史文字匹配',
  pregnancy_note VARCHAR(500) NULL COMMENT '妊娠期用药提示',
  lactation_note VARCHAR(500) NULL COMMENT '哺乳期用药提示',
  renal_note VARCHAR(500) NULL COMMENT '肾功能不全调整',
  hepatic_note VARCHAR(500) NULL COMMENT '肝功能不全调整',
  pediatric_note VARCHAR(500) NULL COMMENT '儿童用药提示',
  source VARCHAR(255) NOT NULL COMMENT '依据，如 药品说明书（厂家，修订日期）或本院处方集版本',
  review_status VARCHAR(16) NOT NULL DEFAULT 'UNREVIEWED' COMMENT 'UNREVIEWED / REVIEWED / EXPIRED',
  reviewed_by VARCHAR(64) NULL COMMENT '审核药师',
  reviewed_at DATETIME(6) NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  updated_by BIGINT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_drug_knowledge_generic (generic_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='药品知识（药师维护）';

CREATE TABLE drug_interaction (
  id BIGINT NOT NULL AUTO_INCREMENT,
  subject_a VARCHAR(128) NOT NULL COMMENT '药品通用名或药物类别',
  subject_b VARCHAR(128) NOT NULL COMMENT '药品通用名或药物类别',
  severity VARCHAR(8) NOT NULL COMMENT 'HIGH 禁止合用 / MID 慎用需监测 / LOW 提示',
  description VARCHAR(500) NOT NULL,
  source VARCHAR(255) NOT NULL,
  review_status VARCHAR(16) NOT NULL DEFAULT 'UNREVIEWED',
  reviewed_by VARCHAR(64) NULL,
  reviewed_at DATETIME(6) NULL,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  updated_by BIGINT NULL,
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='药物相互作用（药师维护）';
