// ─── Prompt 模板数据 ───
export const mockAiPrompts = [
  { id: 1, name: '门诊病历生成', module: 'medical_record', promptText: '你是一位神经内科主任医师。请根据以下医患对话记录，生成一份标准门诊病历...', enabled: true, updatedAt: '2026-06-20' },
  { id: 2, name: '处方审核', module: 'prescription_review', promptText: '请审核以下处方是否存在药物相互作用、剂量异常或禁忌症...', enabled: true, updatedAt: '2026-06-20' },
  { id: 3, name: '检查结果解读', module: 'exam_interpret', promptText: '请根据以下检查结果和患者临床信息，给出诊断建议...', enabled: false, updatedAt: '2026-06-22' },
]

// ─── 疾病规则数据 ───
export const mockDiseaseRules = [
  { id: 1, diseaseName: '脑梗死', departmentId: 'dept-001', departmentName: '神经内科', keywords: '偏瘫,言语不清,CT,梗死灶', priority: 1, enabled: true, updatedAt: '2026-06-15' },
  { id: 2, diseaseName: '冠心病', departmentId: 'dept-002', departmentName: '心血管内科', keywords: '胸痛,心电图,ST段,肌钙蛋白', priority: 2, enabled: true, updatedAt: '2026-06-15' },
  { id: 3, diseaseName: '2型糖尿病', departmentId: 'dept-005', departmentName: '内分泌科', keywords: '血糖,糖化血红蛋白,多饮多尿', priority: 3, enabled: false, updatedAt: '2026-06-18' },
]

// ─── 指标规则数据 ───
export const mockIndicatorRules = [
  { id: 1, indicatorName: '白细胞计数', itemType: 'lab', normalRange: '3.5-9.5', unit: '×10⁹/L', criticalLow: '1.0', criticalHigh: '30.0', enabled: true, updatedAt: '2026-06-10' },
  { id: 2, indicatorName: '空腹血糖', itemType: 'lab', normalRange: '3.9-6.1', unit: 'mmol/L', criticalLow: '2.2', criticalHigh: '25.0', enabled: true, updatedAt: '2026-06-10' },
  { id: 3, indicatorName: 'CT 梗死灶直径', itemType: 'exam', normalRange: '0', unit: 'mm', criticalLow: '', criticalHigh: '50', enabled: true, updatedAt: '2026-06-12' },
]

