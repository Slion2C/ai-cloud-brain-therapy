-- Versioned teaching workflow policies, not clinical guidelines or local reference thresholds.
ALTER TABLE lab_workspace ADD COLUMN confirmation_history LONGTEXT NULL;
INSERT INTO rag_document (title,doc_type,source,version,enabled,created_at,scene,status,chunk_count,vector_status) VALUES
('血常规指标核对规则','WORKFLOW_POLICY','repo:docs/lab-workflow.md#cbc','2026-09-v1',TRUE,NOW(6),'LAB_CBC','READY',1,'PENDING'),
('尿常规指标核对规则','WORKFLOW_POLICY','repo:docs/lab-workflow.md#urinalysis','2026-09-v1',TRUE,NOW(6),'LAB_URINALYSIS','READY',1,'PENDING'),
('肝功能指标核对规则','WORKFLOW_POLICY','repo:docs/lab-workflow.md#liver','2026-09-v1',TRUE,NOW(6),'LAB_LIVER_FUNCTION','READY',1,'PENDING'),
('肾功能指标核对规则','WORKFLOW_POLICY','repo:docs/lab-workflow.md#renal','2026-09-v1',TRUE,NOW(6),'LAB_RENAL_FUNCTION','READY',1,'PENDING'),
('血糖指标核对规则','WORKFLOW_POLICY','repo:docs/lab-workflow.md#glucose','2026-09-v1',TRUE,NOW(6),'LAB_GLUCOSE','READY',1,'PENDING');

INSERT INTO rag_chunk(document_id,content,keywords,scene,enabled,created_at,chunk_index,start_offset,end_offset)
SELECT id,CONCAT('教学工作流程要求：只使用医生确认的本次指标、标本和采样条件。保留小数、比较符、定性等级、原始单位及来源。参考范围未提供时保持缺失，不套用通用区间，不生成危急值或通知。前后趋势只连接标准指标、单位、标本、必要条件与检测方法相同的记录，未知采样时间不作变化分析。',CASE scene
 WHEN 'LAB_CBC' THEN '血常规：白细胞分类百分比与绝对计数分别记录；WBC、RBC、HGB、PLT等名称相近不合并，不从单项异常推断病原或血液病。'
 WHEN 'LAB_URINALYSIS' THEN '尿常规：区分试纸与镜检、定性与定量，/HPF与/μL不直接换算，阴性和阳性等级按原文展示，不转连续数值。'
 WHEN 'LAB_LIVER_FUNCTION' THEN '肝功能：ALT、AST、总胆红素、直接胆红素、白蛋白等分别记录；不根据这些指标自动推断肝炎病因。'
 WHEN 'LAB_RENAL_FUNCTION' THEN '肾功能：肌酐、尿素、尿素氮和尿酸分别记录；eGFR仅引用已有报告，不自行计算或自动判断慢性肾病分期。'
 ELSE '血糖：核对空腹、随机、餐后、OGTT时间点与真实采样时间；条件不同或未知不生成趋势结论，单次数值不自动确诊糖尿病。' END),
 CASE scene WHEN 'LAB_CBC' THEN '血常规,WBC,RBC,HGB,PLT,NEUT,LYMPH' WHEN 'LAB_URINALYSIS' THEN '尿常规,尿,PROTEIN,NITRITE,SG,PH' WHEN 'LAB_LIVER_FUNCTION' THEN '肝功能,ALT,AST,TBIL,DBIL,ALB' WHEN 'LAB_RENAL_FUNCTION' THEN '肾功能,CREA,UREA,BUN,UA,EGFR' ELSE '血糖,GLU,空腹,随机,OGTT' END,
 scene,TRUE,NOW(6),0,0,0 FROM rag_document WHERE scene LIKE 'LAB_%' AND doc_type='WORKFLOW_POLICY' AND version='2026-09-v1';

INSERT INTO rag_document (title,doc_type,source,version,enabled,created_at,scene,status,chunk_count,vector_status)
SELECT CONCAT(title,' · 空槽模板'),'REPORT_TEMPLATE','repo:docs/lab-workflow.md#templates','2026-09-v1',TRUE,NOW(6),scene,'READY',1,'PENDING'
FROM rag_document WHERE scene LIKE 'LAB_%' AND doc_type='WORKFLOW_POLICY' AND version='2026-09-v1';
INSERT INTO rag_chunk(document_id,content,keywords,scene,enabled,created_at,chunk_index,start_offset,end_offset)
SELECT id,'结果摘要：[仅本次确认指标及实际参考范围]；异常解读：[有来源的事实，未提供项目不补正常]；建议：[仅适用的已审核临床规范可以支持额外建议]；局限：[缺失采样、方法、参考范围和资料冲突]；引用：[实际片段来源和版本]。空槽不自动填充。','',scene,TRUE,NOW(6),0,0,0
FROM rag_document WHERE scene LIKE 'LAB_%' AND doc_type='REPORT_TEMPLATE' AND version='2026-09-v1';
