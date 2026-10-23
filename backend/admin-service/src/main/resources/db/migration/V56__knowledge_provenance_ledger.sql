-- 知识来源台账：知识文档和规则表记录出处、版本与医学审核状态，便于追溯和到期复审。
-- 现有内容均为团队编写，没有外部权威出处，也没有医学审核记录，因此统一标为「未审核」，不伪造审核人。

ALTER TABLE rag_document
  ADD COLUMN review_status VARCHAR(16) NOT NULL DEFAULT 'UNREVIEWED' COMMENT 'UNREVIEWED 未审核 / REVIEWED 已审核 / EXPIRED 待复审',
  ADD COLUMN reviewed_by VARCHAR(64) NULL COMMENT '审核人（姓名与职称）',
  ADD COLUMN reviewed_at DATETIME(6) NULL,
  ADD COLUMN review_due DATE NULL COMMENT '下次复审日期';

ALTER TABLE rag_knowledge
  ADD COLUMN source VARCHAR(255) NULL COMMENT '出处，如指南名称、版本与条款',
  ADD COLUMN version VARCHAR(32) NULL,
  ADD COLUMN review_status VARCHAR(16) NOT NULL DEFAULT 'UNREVIEWED',
  ADD COLUMN reviewed_by VARCHAR(64) NULL,
  ADD COLUMN reviewed_at DATETIME(6) NULL;

ALTER TABLE disease_rule
  ADD COLUMN source VARCHAR(255) NULL COMMENT '出处，如指南名称、版本与条款',
  ADD COLUMN version VARCHAR(32) NULL,
  ADD COLUMN review_status VARCHAR(16) NOT NULL DEFAULT 'UNREVIEWED',
  ADD COLUMN reviewed_by VARCHAR(64) NULL,
  ADD COLUMN reviewed_at DATETIME(6) NULL;

ALTER TABLE clinical_indicator_rule
  ADD COLUMN source VARCHAR(255) NULL COMMENT '出处，如参考区间标准或本院检验科文件',
  ADD COLUMN version VARCHAR(32) NULL,
  ADD COLUMN review_status VARCHAR(16) NOT NULL DEFAULT 'UNREVIEWED',
  ADD COLUMN reviewed_by VARCHAR(64) NULL,
  ADD COLUMN reviewed_at DATETIME(6) NULL;

UPDATE rag_knowledge SET source = '团队编写，无外部出处' WHERE source IS NULL;
UPDATE disease_rule SET source = '团队编写，无外部出处' WHERE source IS NULL;
UPDATE clinical_indicator_rule SET source = '团队编写，无外部出处' WHERE source IS NULL;

-- 三份早期种子文档只有标题、没有正文（引用的 classpath 种子文件不存在），检索永远命中不到。
-- 停用并写明原因，避免在知识库列表中显得可用；需补充经审核的正文后重新上传。
UPDATE rag_document
SET enabled = 0,
    vector_error_message = '无正文：引用的种子文件不存在。请补充经医学审核的内容后重新上传。'
WHERE source IN ('classpath:seed/triage-rules', 'classpath:seed/prescription-rules', 'classpath:seed/result-rules')
  AND chunk_count = 0;
