-- 实训题库医学审核：由出题人以外的临床教师逐题审核并签名，记录结论与意见。
-- 审核时记下题目内容（题面、答案、各阶段内容与答案）的指纹；之后内容有改动即视为待复审，发布/分组等设置变化不影响。

CREATE TABLE training_case_review (
  id BIGINT NOT NULL AUTO_INCREMENT,
  case_id BIGINT NOT NULL,
  reviewer_id BIGINT NOT NULL COMMENT '审核教师 doctor_account.id',
  reviewer_name VARCHAR(64) NOT NULL COMMENT '审核时的姓名',
  reviewer_title VARCHAR(64) NULL COMMENT '审核时的职称',
  verdict VARCHAR(24) NOT NULL COMMENT 'APPROVED 通过 / CHANGES_REQUESTED 需修改',
  note VARCHAR(1000) NULL COMMENT '审核意见；需修改时必填',
  content_hash CHAR(64) NOT NULL COMMENT '审核时题目内容的 SHA-256',
  created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (id),
  KEY idx_training_case_review_case (case_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='实训题目医学审核记录';
