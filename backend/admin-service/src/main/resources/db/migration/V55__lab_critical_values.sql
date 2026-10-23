-- 检验危急值：阈值由检验科按本院危急值制度维护，系统不预置任何数值，也不由 AI 生成。
-- 检验医生提交结果时按规则逐项比对（只比对已核对、单位一致的数值指标），命中即记录事件并通知开单医生，开单医生确认后闭环。

CREATE TABLE lab_critical_rule (
  id BIGINT NOT NULL AUTO_INCREMENT,
  profile_code VARCHAR(32) NULL COMMENT '检验类型 CBC/GLUCOSE…；为空表示任意检验项目',
  indicator_code VARCHAR(32) NULL COMMENT '标准指标编码，如 K、GLU；与 indicator_name 至少填一个',
  indicator_name VARCHAR(100) NULL COMMENT '指标名称，未映射标准编码的手工指标按名称匹配',
  unit VARCHAR(32) NOT NULL COMMENT '单位；结果单位不一致时不比对、不换算',
  critical_low DECIMAL(18,6) NULL COMMENT '小于等于此值为危急值',
  critical_high DECIMAL(18,6) NULL COMMENT '大于等于此值为危急值',
  age_min INT NULL COMMENT '适用最小年龄（含），为空不限',
  age_max INT NULL COMMENT '适用最大年龄（含），为空不限',
  gender VARCHAR(8) NULL COMMENT '男 / 女，为空不限',
  basis VARCHAR(255) NOT NULL COMMENT '制度依据，如本院危急值管理制度文号及版本',
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  updated_by BIGINT NULL COMMENT '最后修改的管理员',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_lab_critical_rule_lookup (enabled, indicator_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='检验危急值规则';

CREATE TABLE lab_critical_event (
  id BIGINT NOT NULL AUTO_INCREMENT,
  lab_result_id BIGINT NOT NULL,
  lab_order_id BIGINT NOT NULL,
  patient_id BIGINT NOT NULL,
  ordering_doctor_id BIGINT NULL COMMENT '开单医生 doctor.id',
  rule_id BIGINT NOT NULL,
  indicator_name VARCHAR(100) NOT NULL,
  value_text VARCHAR(64) NOT NULL,
  unit VARCHAR(32) NOT NULL,
  direction VARCHAR(8) NOT NULL COMMENT 'LOW / HIGH',
  threshold_text VARCHAR(64) NOT NULL COMMENT '命中时的阈值，如 ≤2.5',
  status VARCHAR(16) NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN 待确认 / ACKED 已确认',
  reported_by BIGINT NOT NULL COMMENT '提交结果的检验医生账号',
  notified TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已成功发出通知',
  acked_by BIGINT NULL COMMENT '确认的医生账号',
  acked_at DATETIME(6) NULL,
  ack_note VARCHAR(500) NULL COMMENT '处置说明',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_lab_critical_event_doctor (ordering_doctor_id, status),
  KEY idx_lab_critical_event_result (lab_result_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='检验危急值事件';
