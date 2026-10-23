-- Authored workflow policies, NOT attributed clinical guidelines. No diagnostic thresholds or follow-up intervals.
-- Clinical guidelines must be reviewed, versioned and uploaded separately before they can support recommendations.
INSERT INTO rag_document (title,doc_type,source,version,enabled,created_at,scene,status,chunk_count,vector_status) VALUES
('头颅CT资料范围与描述约束','WORKFLOW_POLICY','repo:docs/exam-ai-workflow.md#head-ct','2026-09-v1',TRUE,NOW(6),'EXAM_HEAD_CT','READY',1,'PENDING'),
('胸部CT资料范围与描述约束','WORKFLOW_POLICY','repo:docs/exam-ai-workflow.md#chest-ct','2026-09-v1',TRUE,NOW(6),'EXAM_CHEST_CT','READY',1,'PENDING'),
('十二导联心电图资料与参数约束','WORKFLOW_POLICY','repo:docs/exam-ai-workflow.md#ecg','2026-09-v1',TRUE,NOW(6),'EXAM_ECG_12LEAD','READY',1,'PENDING'),
('腹部超声器官覆盖与描述约束','WORKFLOW_POLICY','repo:docs/exam-ai-workflow.md#ultrasound','2026-09-v1',TRUE,NOW(6),'EXAM_ABDOMINAL_US','READY',1,'PENDING'),
('头颅CT空槽报告模板','REPORT_TEMPLATE','repo:docs/exam-ai-workflow.md#templates','2026-09-v1',TRUE,NOW(6),'EXAM_HEAD_CT','READY',1,'PENDING'),
('胸部CT空槽报告模板','REPORT_TEMPLATE','repo:docs/exam-ai-workflow.md#templates','2026-09-v1',TRUE,NOW(6),'EXAM_CHEST_CT','READY',1,'PENDING'),
('十二导联心电图空槽报告模板','REPORT_TEMPLATE','repo:docs/exam-ai-workflow.md#templates','2026-09-v1',TRUE,NOW(6),'EXAM_ECG_12LEAD','READY',1,'PENDING'),
('腹部超声空槽报告模板','REPORT_TEMPLATE','repo:docs/exam-ai-workflow.md#templates','2026-09-v1',TRUE,NOW(6),'EXAM_ABDOMINAL_US','READY',1,'PENDING');

INSERT INTO rag_chunk(document_id,content,keywords,scene,enabled,created_at,chunk_index,start_offset,end_offset)
SELECT id, CASE scene
 WHEN 'EXAM_HEAD_CT' THEN '本项目资料充分性规则：只描述医生确认的所选切片所见。需保留脑窗、骨窗、侧别标记与切片顺序；未显示结构记为无法评价。左右标记不清不推断侧别，无标尺不估计毫米值，截图不反推HU。可按脑实质密度、可见出血征象、脑室脑沟、中线及占位效应组织所见；少量阴性切片不能排除脑出血或脑梗死。此为工程范围约束，不是临床诊断规范。'
 WHEN 'EXAM_CHEST_CT' THEN '本项目资料充分性规则：记录肺窗、纵隔窗、增强状态及所选切片范围。按肺实质、气道、胸膜胸腔、纵隔组织已确认所见；同一候选病灶跨切片由医生归组，不能按图片数计算结节数。无标尺不估计直径，无既往资料不写稳定或增大。年龄、风险、大小、结节类型及适用条件不完整时列为待补信息，不给随访间隔。此为工程范围约束，不是临床诊断规范。'
 WHEN 'EXAM_ECG_12LEAD' THEN '本项目资料充分性规则：记录导联完整性、记录质量、走纸速度、增益和校准标记。按心率节律、PR/QRS/QT/QTc及P波、QRS、ST-T组织确认所见。设备打印数值、已有诊断文字、模型观察和医生录入分别标注来源；设备结论不作为独立识别证明。首版不作像素波形计量，精确参数须清晰打印或医生确认。缺导联、伪差或临床信息不足时保留局限性。此为工程范围约束，不是心电图诊断标准。'
 ELSE '本项目资料充分性规则：按申请检查范围和实际图片，分肝、胆囊胆道、胰、脾、肾等器官记录已提供、显示受限或未提供。描述医生确认的形态轮廓、回声、尺寸、局灶发现及可见血流。缺图不能默认正常；无多普勒不描述血流，无测量标记不估计尺寸，静态图不能确认压痛或动态变化。专项病变规则须单独核对适用条件。此为工程范围约束，不是超声诊断规范。' END,
 CASE scene WHEN 'EXAM_HEAD_CT' THEN '头颅,脑,出血,密度,中线,脑室,颅骨,切片'
 WHEN 'EXAM_CHEST_CT' THEN '胸部,肺,结节,气道,胸膜,纵隔,切片'
 WHEN 'EXAM_ECG_12LEAD' THEN '心电,导联,心率,节律,PR,QRS,QT,ST,伪差'
 ELSE 'organ:GENERAL,肝,胆,胰,脾,肾,超声,回声,血流,尺寸' END,
 scene,TRUE,NOW(6),0,0,0 FROM rag_document WHERE doc_type='WORKFLOW_POLICY' AND version='2026-09-v1' AND scene LIKE 'EXAM_%';

INSERT INTO rag_chunk(document_id,content,keywords,scene,enabled,created_at,chunk_index,start_offset,end_offset)
SELECT id, CASE scene
 WHEN 'EXAM_HEAD_CT' THEN '资料范围：[实际选择范围与缺口]；影像所见：[仅医生确认内容]；提示：[不增加病灶]；局限性：[未显示结构和无法判断项]。空槽不得自动填正常。'
 WHEN 'EXAM_CHEST_CT' THEN '扫描资料：[窗位、增强状态、切片范围]；分结构所见：[确认内容及病灶分组]；主要提示：[确认事实]；建议：[适用规范和完整条件才可填写]；局限性：[缺失资料]。空槽不得自动填正常。'
 WHEN 'EXAM_ECG_12LEAD' THEN '记录质量：[导联、速度、增益、伪差]；心率与节律：[确认内容]；参数：[可读或医生录入数值及来源]；波形所见：[确认内容]；心电图提示：[确认事实]；局限性：[缺失资料]。空槽不得自动补测量值。'
 ELSE '检查范围：[本次申请器官]；分器官所见：[已提供／显示受限／未提供及确认描述]；主要提示：[主要异常]；建议：[适用规范和完整条件才可填写]；局限性：[静态图片和覆盖限制]。未检查器官不得填正常。' END,
 CASE WHEN scene='EXAM_ABDOMINAL_US' THEN 'organ:GENERAL' ELSE '' END,scene,TRUE,NOW(6),0,0,0
FROM rag_document WHERE doc_type='REPORT_TEMPLATE' AND version='2026-09-v1' AND scene LIKE 'EXAM_%';
