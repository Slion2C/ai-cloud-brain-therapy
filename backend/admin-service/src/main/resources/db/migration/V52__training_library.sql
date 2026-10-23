-- 实训基础题库：学生端按专栏 track + 分组 group_code 展示；origin 区分基础题库（LIBRARY）与导师发布（TEACHER）。
-- 临床题按主诉分组，所属系统 topic 在学生提交后才显示，避免分类泄露诊断方向。
-- 新增题型 LAB_READING（检验判读）沿用 training_case_stage，只有一个 LAB 阶段。

ALTER TABLE training_case
  ADD COLUMN track VARCHAR(16) NULL COMMENT 'CLINICAL / IMAGING / ECG / LAB',
  ADD COLUMN group_code VARCHAR(32) NULL COMMENT '专栏内分组，如 FEVER、HEAD_CT、CBC',
  ADD COLUMN origin VARCHAR(16) NOT NULL DEFAULT 'TEACHER' COMMENT 'LIBRARY 基础题库 / TEACHER 导师发布';

-- 已有的分阶段病例归入临床思维；分组由教师在挑战设置里补选。
UPDATE training_case SET track = 'CLINICAL' WHERE case_type = 'STAGED' AND track IS NULL;
