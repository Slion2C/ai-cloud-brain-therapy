-- V78__complete_training_visit_stages.sql
-- 补齐 CASE20261013-* 十个演示病例的实训流程三要素：
--   A. AI 分诊（registration.triage_result_id -> triage_result）
--   B. 已确认影像（exam_ai_task ANALYSIS/SUCCEEDED）
--   C. 已完成检验（lab_result.snapshot_json）
-- 均以演示数据标注，不是临床结论。不删除原有问诊、检查单和处方。可重复执行。

SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- A. AI 分诊：triage_result_id 为空时插入 triage_result 并回写
-- ---------------------------------------------------------------------------
INSERT INTO triage_result (
  patient_id, symptom_description, recommended_department_id, recommended_doctor_id,
  recommended_department, risk_level, reason, suggestions_json, status,
  mock_used, model_used, rag_used, created_at
)
SELECT
  r.patient_id, r.symptom_description, r.department_id, r.doctor_id,
  d.name, '中风险', '演示 AI 分诊，不是临床结论',
  CONCAT('{"demoRegistration":"', r.registration_no, '"}'), 'CONFIRMED',
  1, 0, 0, NOW(6)
FROM registration r
LEFT JOIN department d ON d.id = r.department_id
WHERE r.registration_no LIKE 'CASE20261013-%'
  AND r.triage_result_id IS NULL
  AND NOT EXISTS (
    SELECT 1 FROM triage_result t
    WHERE t.suggestions_json = CONCAT('{"demoRegistration":"', r.registration_no, '"}')
  );

UPDATE registration r
JOIN triage_result t
  ON t.suggestions_json = CONCAT('{"demoRegistration":"', r.registration_no, '"}')
SET r.triage_result_id = t.id
WHERE r.registration_no LIKE 'CASE20261013-%'
  AND r.triage_result_id IS NULL;

-- ---------------------------------------------------------------------------
-- B. 已确认影像：为缺少已确认 AI 任务的检查单补齐 exam_ai_task
-- ---------------------------------------------------------------------------
INSERT INTO exam_ai_task (
  order_id, doctor_id, kind, profile, status, confirmed_version,
  source_hash, selections_json, scope_text, clinical_context,
  result_json, confirmed_json, review_history_json,
  confirmed_by, confirmed_at, created_at, updated_at, row_version
)
SELECT
  o.id, o.doctor_id, 'ANALYSIS',
  CASE WHEN i.exam_profile_code IS NOT NULL AND i.exam_profile_code <> '' THEN i.exam_profile_code ELSE 'GENERAL' END,
  'SUCCEEDED', 1,
  '4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945',
  '[]',
  '演示病例已确认所见，不是临床结论',
  COALESCE(o.clinical_diagnosis, ''),
  '{"sources":[],"analysis":{"findings":[],"qualityIssues":["演示病例，无真实影像附件"],"missingInformation":[]}}',
  '[{"structure":"演示所见","status":"UNSCORABLE","description":"演示病例，不是临床结论","origin":"DEMO_CASE","sourceRefs":[],"limitation":"无真实影像附件"}]',
  '[]',
  o.doctor_id, NOW(6), NOW(6), NOW(6), 0
FROM exam_order o
JOIN exam_item i ON i.id = o.exam_item_id
WHERE o.order_no LIKE 'CASE20261013-EX-%'
  AND o.doctor_id IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM exam_ai_task t
    WHERE t.order_id = o.id
      AND t.kind = 'ANALYSIS'
      AND t.status = 'SUCCEEDED'
      AND t.confirmed_version > 0
      AND t.confirmed_json IS NOT NULL
      AND t.confirmed_json <> ''
  );

-- ---------------------------------------------------------------------------
-- C. 已完成检验：snapshot_json 为空时写入演示检验快照
-- ---------------------------------------------------------------------------
UPDATE lab_result
SET snapshot_json = '{"sampling":{"collectedAt":"2026-10-06T09:40:00","dateSource":"DEMO","sampleType":"静脉血","timing":"随机","method":"演示","patientVerified":false},"metrics":[{"id":"demo-1","code":"DEMO","name":"演示指标","valueType":"NUMERIC","rawValue":"1","unit":"","referenceText":"演示参考区间","lower":null,"upper":null,"reportedFlag":"UNKNOWN","origin":"DEMO_CASE","refs":[],"reviewed":true,"unreadableReason":null}],"verificationNote":"演示病例，不是临床结论","summary":"演示病例检验结果摘要，非临床结论。","interpretation":"演示病例，非临床结论。"}'
WHERE lab_no LIKE 'CASE20261013-LBR-%'
  AND (snapshot_json IS NULL OR snapshot_json = '');
