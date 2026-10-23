-- 单检查实训案例发布前也要选数据来源类型并完成隐私确认，新建时影像复制到 training/ 前缀（media_json）。
-- 基础题库里的心电图（PTB-XL）和头颅 CT（CQ500）案例来自公开数据集，补上来源类型。
-- 导师自建的单检查案例保持 NULL，由导师在编辑页补选。

UPDATE training_case SET provenance_type = 'PUBLIC_DATASET'
WHERE case_type = 'EXAM_FINDINGS' AND origin = 'LIBRARY' AND provenance_type IS NULL
  AND (provenance LIKE '%PTB-XL%' OR provenance LIKE '%CQ500%');
