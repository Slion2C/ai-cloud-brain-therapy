CREATE TABLE IF NOT EXISTS disease_rule (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    disease_name VARCHAR(128) NOT NULL,
    aliases VARCHAR(512),
    department_name VARCHAR(128),
    symptom_keywords VARCHAR(1024),
    risk_level VARCHAR(32),
    diet_advice TEXT,
    lifestyle_advice TEXT,
    exercise_advice TEXT,
    medication_notes TEXT,
    follow_up_reminder TEXT,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_disease_rule_name UNIQUE (disease_name)
);

CREATE INDEX idx_disease_rule_enabled ON disease_rule (enabled);

CREATE TABLE IF NOT EXISTS clinical_indicator_rule (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    result_type VARCHAR(16) NOT NULL,
    item_name VARCHAR(128) NOT NULL,
    indicator_name VARCHAR(128) NOT NULL,
    normal_range VARCHAR(128),
    abnormal_keywords VARCHAR(1024),
    risk_level VARCHAR(32),
    explanation TEXT,
    suggestion TEXT,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_indicator_rule UNIQUE (result_type, item_name, indicator_name)
);

CREATE INDEX idx_indicator_rule_enabled ON clinical_indicator_rule (enabled);
CREATE INDEX idx_indicator_rule_type_item ON clinical_indicator_rule (result_type, item_name);

INSERT IGNORE INTO disease_rule
(disease_name, aliases, department_name, symptom_keywords, risk_level, diet_advice, lifestyle_advice, exercise_advice, medication_notes, follow_up_reminder)
VALUES
('呼吸道感染', '感冒,咳嗽,咽痛,发热', '呼吸内科', '咳嗽,咽痛,发热,白细胞,CRP,WBC,呼吸道', '中风险',
 '清淡饮食，适当增加饮水，避免饮酒、辛辣刺激和过甜饮料。',
 '注意休息和通风，外出佩戴口罩，减少交叉感染风险。',
 '发热、胸闷或气短时暂停运动，症状缓解后再逐步恢复低强度活动。',
 '按医嘱用药，不自行叠加抗生素或退热药；若出现过敏反应应及时就医。',
 '如发热持续、咳嗽加重、气短或胸痛，应及时复诊或线下就医。'),
('胸闷胸痛', '胸闷,胸痛,心悸,气短', '心内科', '胸闷,胸痛,心悸,气短,心电图,ST-T,心律', '中风险',
 '控制高盐和高脂饮食，少吃油炸、腌制食品，保持规律进餐。',
 '避免熬夜、情绪激动和突然剧烈活动，记录胸闷胸痛发生时间和诱因。',
 '症状未明确前以休息为主，稳定后再按医生建议进行低强度有氧运动。',
 '如正在使用心血管相关药物，应按医嘱规律服用，不自行停药。',
 '若胸痛持续、伴大汗或呼吸困难，应尽快急诊评估。'),
('腹痛腹泻', '腹痛,腹泻,胃肠炎,恶心,呕吐', '消化内科', '腹痛,腹泻,恶心,呕吐,胃痛,消化', '低风险',
 '少量多餐，避免生冷、油腻和刺激性食物，注意补充水分。',
 '规律进食，注意饮食卫生，避免饮酒和空腹饮浓茶咖啡。',
 '腹痛腹泻明显时减少运动，待症状稳定后恢复轻度活动。',
 '止泻、抗感染或胃药需按医嘱使用，避免自行长期服药。',
 '如出现持续腹痛、黑便、脱水或高热，应及时复诊。'),
('头晕麻木', '头晕,麻木,头痛,肢体无力', '神经内科', '头晕,麻木,头痛,肢体无力,言语不清', '中风险',
 '饮食保持均衡，避免过度节食，注意补充水分。',
 '避免突然起身和长时间低头，记录头晕麻木发生频率和持续时间。',
 '症状明显时避免独自运动和驾驶，稳定后再进行舒缓活动。',
 '如正在使用降压、降糖或抗凝药物，应规律服用并监测相关指标。',
 '若出现肢体无力、口角歪斜、言语不清，应立即急诊就医。'),
('高血压管理', '高血压,血压升高,血压波动', '心内科', '高血压,血压,头晕,心悸', '中风险',
 '限制盐摄入，增加蔬菜、全谷物和优质蛋白，减少腌制食品。',
 '每日固定时间监测血压并记录，保持规律作息和体重管理。',
 '优先选择快走、舒缓操等中低强度运动，避免突然高强度运动。',
 '降压药需按医嘱规律服用，不因单次血压正常自行停药。',
 '如血压持续明显升高或伴胸痛、头痛、视物模糊，应及时复诊。');

INSERT IGNORE INTO clinical_indicator_rule
(result_type, item_name, indicator_name, normal_range, abnormal_keywords, risk_level, explanation, suggestion)
VALUES
('LAB', '血常规', '白细胞', '4-10 x10^9/L', '白细胞偏高,WBC↑,WBC偏高,白细胞升高', '中风险',
 '白细胞升高可能提示感染、炎症反应或应激状态。',
 '建议结合体温、症状和医生查体判断，必要时按医嘱复查血常规或完善感染相关检查。'),
('LAB', 'C反应蛋白', 'CRP', '<10 mg/L', 'CRP偏高,CRP↑,CRP升高,C反应蛋白升高', '中风险',
 'CRP 升高常见于感染或炎症活动，需结合临床症状综合判断。',
 '建议关注发热、咳嗽、疼痛等症状变化，并遵医嘱复查或进一步评估。'),
('LAB', '血糖', '血糖', '空腹 3.9-6.1 mmol/L', '血糖偏高,血糖异常,葡萄糖升高', '中风险',
 '血糖异常需要结合空腹或餐后状态、近期饮食和既往糖代谢情况判断。',
 '建议记录血糖趋势，必要时完善糖化血红蛋白或内分泌评估。'),
('LAB', '肝功能', '转氨酶', '按实验室参考范围', 'ALT升高,AST升高,转氨酶升高,肝功能异常', '中风险',
 '肝功能指标异常可能与药物、饮酒、感染或基础肝病有关。',
 '建议避免饮酒和自行用药，按医嘱复查肝功能或进一步评估。'),
('LAB', '肾功能', '肌酐', '按实验室参考范围', '肌酐升高,尿素氮升高,肾功能异常', '中风险',
 '肾功能相关指标异常需要结合饮水、用药、基础疾病和既往趋势判断。',
 '建议避免自行使用肾毒性药物，按医嘱复查或肾内科评估。'),
('EXAM', '胸部 CT', '影像表现', '未见明显异常', '未见明显异常,无明显异常', '低风险',
 '胸部 CT 未见明显异常通常提示本次影像未发现明确结构性异常。',
 '仍需结合咳嗽、胸闷、发热等症状随访，如症状持续或加重应复诊。'),
('EXAM', '心电图', 'ST-T/心律', '按报告参考', '心律失常,ST-T改变,心电图异常,早搏', '中风险',
 '心电图异常需要结合胸闷、心悸、胸痛及既往心血管病史判断。',
 '建议按医生意见复诊心内科，必要时完善动态心电图或心肌损伤相关检查。');
