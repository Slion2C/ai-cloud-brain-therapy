-- 实训挑战榜：临床专题、难度星级（AI 建议 + 教师确认）和每次作答的得分率。
-- category 仍表示题目陷阱类型，只给教师看；学生端按 topic 分组。

ALTER TABLE training_case
  ADD COLUMN topic VARCHAR(32) NULL,
  ADD COLUMN difficulty TINYINT NULL COMMENT '教师确认的星级 1-5',
  ADD COLUMN difficulty_note VARCHAR(500) NULL,
  ADD COLUMN difficulty_ai TINYINT NULL COMMENT 'AI 建议星级，仅供教师参考',
  ADD COLUMN difficulty_ai_reason TEXT NULL,
  ADD COLUMN difficulty_ai_at DATETIME(6) NULL;

-- 提交时写入，0.0000-1.0000；此前已提交的作答为 NULL，排行榜按 0 处理并在文档说明。
ALTER TABLE training_attempt
  ADD COLUMN score_rate DECIMAL(5,4) NULL;
