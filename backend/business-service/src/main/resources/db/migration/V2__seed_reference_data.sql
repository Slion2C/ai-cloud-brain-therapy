SET NAMES utf8mb4;

INSERT IGNORE INTO department (name, description, enabled, created_at) VALUES
('心内科', '心血管疾病、胸闷胸痛、心悸等相关诊疗科室', TRUE, NOW(6)),
('呼吸内科', '发热、咳嗽、气短、呼吸困难等相关诊疗科室', TRUE, NOW(6)),
('消化内科', '腹痛、恶心、呕吐、腹泻等相关诊疗科室', TRUE, NOW(6)),
('神经内科', '头痛、头晕、麻木等相关诊疗科室', TRUE, NOW(6)),
('全科医学科', '常见轻症、无法归类症状与综合初诊科室', TRUE, NOW(6));

INSERT IGNORE INTO exam_item (name, category, description, body_part, price, enabled, created_at) VALUES
('心电图', '心电功能检查', '记录心脏电活动，用于辅助判断心律失常、心肌缺血等问题。', '心脏', 35.00, TRUE, NOW(6)),
('胸部 CT', '影像检查', '通过胸部断层影像观察肺部、纵隔和胸腔结构。', '胸部', 260.00, TRUE, NOW(6)),
('腹部超声', '超声检查', '用于观察肝胆胰脾等腹部脏器形态和异常回声。', '腹部', 120.00, TRUE, NOW(6)),
('头颅 CT', '影像检查', '用于辅助判断颅内出血、占位、外伤等颅脑问题。', '头颅', 240.00, TRUE, NOW(6));

INSERT IGNORE INTO lab_item (name, category, description, sample_type, price, enabled, created_at) VALUES
('血常规', '血液检验', '检测白细胞、红细胞、血红蛋白、血小板等指标。', '静脉血', 25.00, TRUE, NOW(6)),
('尿常规', '尿液检验', '检测尿蛋白、尿糖、尿潜血等尿液指标。', '尿液', 15.00, TRUE, NOW(6)),
('肝功能', '生化检验', '检测转氨酶、胆红素、白蛋白等肝功能指标。', '静脉血', 60.00, TRUE, NOW(6)),
('肾功能', '生化检验', '检测肌酐、尿素氮、尿酸等肾功能相关指标。', '静脉血', 50.00, TRUE, NOW(6)),
('血糖', '生化检验', '检测空腹或随机血糖水平。', '静脉血', 10.00, TRUE, NOW(6));

INSERT IGNORE INTO ai_prompt_template (scene, name, template_content, version, enabled, created_at, updated_at) VALUES
('TRIAGE', 'default_triage_prompt', '你是医疗智能分诊助手，请根据患者症状、病史和知识库依据输出推荐科室、风险等级、分析依据和注意事项。', 'v1', TRUE, NOW(6), NOW(6)),
('MEDICAL_RECORD', 'default_record_prompt', '你是门诊电子病历助手，请根据问诊记录生成结构化病历草稿，医生确认后才可保存。', 'v1', TRUE, NOW(6), NOW(6)),
('PRESCRIPTION_REVIEW', 'default_prescription_review_prompt', '你是处方安全审核助手，请识别过敏、禁忌和相互作用风险，并给出审核建议。', 'v1', TRUE, NOW(6), NOW(6)),
('CLINICAL_RESULT_INTERPRETATION', 'default_result_prompt', '你是检查检验结果解释助手，请基于结果摘要和医生解读生成患者可理解的辅助解释。', 'v1', TRUE, NOW(6), NOW(6)),
('HEALTH_ADVICE', 'default_health_advice_prompt', '你是健康管理助手，请基于最近诊疗数据生成饮食、生活方式、运动、用药和复诊建议。', 'v1', TRUE, NOW(6), NOW(6));

INSERT IGNORE INTO rag_knowledge (scene, primary_keyword, synonyms_json, title, content, department_name, risk_level, priority, enabled, created_at) VALUES
('TRIAGE', '胸闷', '["胸痛","气短","心悸"]', '胸闷胸痛分诊规则', '胸闷、胸痛、气短、心悸等症状优先考虑心内科，若疼痛剧烈或伴呼吸困难需提示高风险。', '心内科', '中风险', 100, TRUE, NOW(6)),
('TRIAGE', '发热', '["咳嗽","咽痛","呼吸困难"]', '发热咳嗽分诊规则', '发热、咳嗽、咽痛、呼吸困难等症状优先考虑呼吸内科。', '呼吸内科', '中风险', 90, TRUE, NOW(6)),
('TRIAGE', '腹痛', '["胃痛","恶心","呕吐","腹泻"]', '腹痛腹泻分诊规则', '腹痛、胃痛、恶心、呕吐、腹泻等症状优先考虑消化内科。', '消化内科', '低风险', 80, TRUE, NOW(6)),
('TRIAGE', '头痛', '["头晕","麻木"]', '头痛头晕分诊规则', '头痛、头晕、肢体麻木等症状优先考虑神经内科。', '神经内科', '中风险', 80, TRUE, NOW(6)),
('TRIAGE', '常见轻症', '["乏力","不适","无法归类"]', '全科默认分诊规则', '症状较轻或无法明确归类时可优先推荐全科医学科进行初诊。', '全科医学科', '低风险', 10, TRUE, NOW(6));

INSERT IGNORE INTO rag_document (title, doc_type, source, version, enabled, created_at) VALUES
('分诊规则基础知识', 'TRIAGE', 'classpath:seed/triage-rules', 'v1', TRUE, NOW(6)),
('处方审核基础规则', 'PRESCRIPTION_REVIEW', 'classpath:seed/prescription-rules', 'v1', TRUE, NOW(6)),
('检查检验解释基础规则', 'CLINICAL_RESULT_INTERPRETATION', 'classpath:seed/result-rules', 'v1', TRUE, NOW(6));