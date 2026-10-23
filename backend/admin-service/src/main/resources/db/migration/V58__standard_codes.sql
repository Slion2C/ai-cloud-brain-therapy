-- 标准编码：诊断用 ICD-10（国家临床版），检验项目用 LOINC。编码数据从官方发布文件导入，系统不预置、不凭记忆填写。
-- 病历诊断仍以医生书写的文字为准，编码为可选的结构化补充，便于统计和与病案、医保对接。

CREATE TABLE diagnosis_code (
  id BIGINT NOT NULL AUTO_INCREMENT,
  code_system VARCHAR(32) NOT NULL COMMENT '如 ICD10_CN_CLINICAL_2.0',
  code VARCHAR(32) NOT NULL,
  name VARCHAR(255) NOT NULL,
  pinyin VARCHAR(255) NULL COMMENT '拼音首字母，便于检索',
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  import_batch VARCHAR(64) NOT NULL COMMENT '导入批次，记录来源文件与日期',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  UNIQUE KEY uk_diagnosis_code (code_system, code),
  KEY idx_diagnosis_code_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='诊断编码字典（从官方文件导入）';

CREATE TABLE code_import_batch (
  id VARCHAR(64) NOT NULL,
  code_system VARCHAR(32) NOT NULL,
  source_file VARCHAR(255) NOT NULL COMMENT '官方文件名称与版本',
  row_count INT NOT NULL,
  imported_by BIGINT NOT NULL,
  imported_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='标准编码导入记录';

ALTER TABLE medical_record
  ADD COLUMN diagnosis_code VARCHAR(32) NULL COMMENT '主要诊断编码（可选）',
  ADD COLUMN diagnosis_code_system VARCHAR(32) NULL;

ALTER TABLE lab_item
  ADD COLUMN loinc_code VARCHAR(16) NULL COMMENT 'LOINC 编码（可选，按 LOINC 官方文件映射）';

ALTER TABLE exam_item
  ADD COLUMN standard_code VARCHAR(32) NULL COMMENT '检查项目标准编码（可选）';
