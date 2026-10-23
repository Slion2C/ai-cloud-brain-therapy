-- 将实训案例显式分配到场次。学生只能看到自己注册场次已分配的案例。
CREATE TABLE training_invite_case (
  invite_id BIGINT NOT NULL,
  case_id BIGINT NOT NULL,
  assigned_by BIGINT NOT NULL,
  assigned_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (invite_id, case_id),
  KEY idx_training_invite_case_case (case_id, invite_id),
  CONSTRAINT fk_training_invite_case_invite FOREIGN KEY (invite_id) REFERENCES training_invite(id) ON DELETE CASCADE,
  CONSTRAINT fk_training_invite_case_case FOREIGN KEY (case_id) REFERENCES training_case(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='实训场次与案例分配';

-- 基础题库是所有已存在场次的共同起始内容；教师案例必须由教师明确分配。
INSERT IGNORE INTO training_invite_case (invite_id, case_id, assigned_by, assigned_at)
SELECT i.id, c.id, i.created_by, CURRENT_TIMESTAMP(6)
FROM training_invite i
JOIN training_case c ON c.origin = 'LIBRARY' AND c.status = 'PUBLISHED';
