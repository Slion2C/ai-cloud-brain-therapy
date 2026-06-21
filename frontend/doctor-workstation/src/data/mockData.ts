// @ts-nocheck
// 患者数据
export const mockPatients = [
  { id: 1, name: '王建国', age: 67, gender: '男', complaint: '突发性头痛伴呕吐 2 小时', risk: 'high', queNo: '01', status: 'wait', phone: '138****5678', allergy: '青霉素过敏' },
  { id: 2, name: '李秀英', age: 52, gender: '女', complaint: '右侧肢体麻木 3 天', risk: 'mid', queNo: '02', status: 'wait', phone: '139****1234', allergy: '' },
  { id: 3, name: '陈志强', age: 43, gender: '男', complaint: '反复头晕 1 周', risk: 'low', queNo: '03', status: 'treating', phone: '137****5678', allergy: '磺胺类' },
  { id: 4, name: '赵丽华', age: 35, gender: '女', complaint: '睡眠障碍 2 月', risk: 'low', queNo: '04', status: 'done', phone: '136****9012', allergy: '' },
  { id: 5, name: '刘伟', age: 58, gender: '男', complaint: '面部麻木、口角歪斜 4h', risk: 'high', queNo: '05', status: 'wait', phone: '135****3456', allergy: '' },
  { id: 6, name: '孙晓梅', age: 28, gender: '女', complaint: '偏头痛 3 天', risk: 'low', queNo: '06', status: 'done', phone: '134****7890', allergy: '' },
  { id: 7, name: '周建国', age: 71, gender: '男', complaint: '行走不稳伴言语不清 1 天', risk: 'high', queNo: '07', status: 'wait', phone: '133****2345', allergy: '阿司匹林' },
  { id: 8, name: '吴芳', age: 45, gender: '女', complaint: '颈后部疼痛 2 周', risk: 'low', queNo: '08', status: 'treating', phone: '132****6789', allergy: '' },
]

export function getPatientById(id) {
  return mockPatients.find(p => p.id === Number(id)) || mockPatients[0]
}

// 检查/检验项目模板
// 检查（不依赖离体标本）— 检查医生负责
export const EXAM_CATEGORIES = {
  // 一、影像类检查
  imaging: [
    { id: 'cxr', name: '胸片', dept: '影像科', group: 'X 线 / DR' },
    { id: 'limb-xr', name: '四肢骨片', dept: '影像科', group: 'X 线 / DR' },
    { id: 'dental-xr', name: '牙片', dept: '影像科', group: 'X 线 / DR' },
    { id: 'abd-xr', name: '腹平片', dept: '影像科', group: 'X 线 / DR' },
    { id: 'ct-head', name: '头部 CT', dept: '影像科', group: 'CT' },
    { id: 'ct-chest', name: '胸部 CT', dept: '影像科', group: 'CT' },
    { id: 'ct-abd', name: '腹部 CT', dept: '影像科', group: 'CT' },
    { id: 'ct-enhanced', name: '增强 CT', dept: '影像科', group: 'CT' },
    { id: 'mri-brain', name: '脑 MRI', dept: '影像科', group: 'MRI 磁共振' },
    { id: 'mri-spine', name: '脊柱 MRI', dept: '影像科', group: 'MRI 磁共振' },
    { id: 'mri-joint', name: '关节 MRI', dept: '影像科', group: 'MRI 磁共振' },
    { id: 'mri-soft', name: '软组织 MRI', dept: '影像科', group: 'MRI 磁共振' },
    { id: 'mri-pelvis', name: '盆腔 MRI', dept: '影像科', group: 'MRI 磁共振' },
    { id: 'us-abd', name: '腹部肝胆胰脾彩超', dept: '超声科', group: 'B 超 / 彩超' },
    { id: 'us-urinary', name: '泌尿系彩超', dept: '超声科', group: 'B 超 / 彩超' },
    { id: 'us-thyroid', name: '甲状腺彩超', dept: '超声科', group: 'B 超 / 彩超' },
    { id: 'us-breast', name: '乳腺彩超', dept: '超声科', group: 'B 超 / 彩超' },
    { id: 'us-cardiac', name: '心脏彩超', dept: '超声科', group: 'B 超 / 彩超' },
    { id: 'us-ob', name: '产科彩超', dept: '超声科', group: 'B 超 / 彩超' },
    { id: 'us-vascular', name: '血管彩超', dept: '超声科', group: 'B 超 / 彩超' },
    { id: 'angio-coronary', name: '冠脉造影', dept: '介入放射科', group: '放射介入造影' },
    { id: 'angio-gi', name: '胃肠造影', dept: '介入放射科', group: '放射介入造影' },
    { id: 'angio-ivp', name: '静脉肾盂造影', dept: '介入放射科', group: '放射介入造影' },
  ],
  // 二、功能检查
  functional: [
    { id: 'ecg', name: '心电图 ECG', dept: '功能检查科', group: '心电检测' },
    { id: 'holter', name: '24h 动态心电图 Holter', dept: '功能检查科', group: '心电检测' },
    { id: 'echo-cardiac', name: '心脏彩超', dept: '功能检查科', group: '心电检测' },
    { id: 'exercise-test', name: '运动平板试验', dept: '功能检查科', group: '心电检测' },
    { id: 'pft-ventilation', name: '肺通气功能', dept: '呼吸科', group: '肺功能检测' },
    { id: 'pft-diffusion', name: '肺换气功能', dept: '呼吸科', group: '肺功能检测' },
    { id: 'pft-asthma', name: '哮喘/慢阻肺筛查', dept: '呼吸科', group: '肺功能检测' },
    { id: 'eeg', name: '脑电图 EEG', dept: '神经内科', group: '神经电生理' },
    { id: 'emg', name: '肌电图', dept: '神经内科', group: '神经电生理' },
    { id: 'iop', name: '眼压测量', dept: '眼科', group: '眼科检查' },
    { id: 'fundus', name: '眼底检查', dept: '眼科', group: '眼科检查' },
    { id: 'vision', name: '视力验光', dept: '眼科', group: '眼科检查' },
    { id: 'hearing', name: '听力测试', dept: '耳鼻喉科', group: '耳鼻喉检查' },
    { id: 'vestibular', name: '前庭功能检查', dept: '耳鼻喉科', group: '耳鼻喉检查' },
  ],
  // 三、内镜微创检查
  endoscopy: [
    { id: 'gastroscopy', name: '胃镜', dept: '消化内科', group: '消化内镜' },
    { id: 'colonoscopy', name: '肠镜', dept: '消化内科', group: '消化内镜' },
    { id: 'capsule', name: '胶囊内镜', dept: '消化内科', group: '消化内镜' },
    { id: 'bronchoscopy', name: '气管镜', dept: '呼吸科', group: '呼吸道内镜' },
    { id: 'nasopharyngoscopy', name: '鼻咽镜', dept: '耳鼻喉科', group: '呼吸道内镜' },
    { id: 'laryngoscopy', name: '喉镜', dept: '耳鼻喉科', group: '呼吸道内镜' },
    { id: 'hysteroscopy', name: '宫腔镜', dept: '妇科', group: '妇科内镜' },
    { id: 'colposcopy', name: '阴道镜', dept: '妇科', group: '妇科内镜' },
    { id: 'cystoscopy', name: '膀胱镜', dept: '泌尿外科', group: '泌尿内镜' },
  ],
  // 四、专科操作类检查
  procedure: [
    { id: 'phys-exam-internal', name: '内科心肺听诊', dept: '内科', group: '体格检查' },
    { id: 'phys-exam-surgical', name: '外科触诊', dept: '外科', group: '体格检查' },
    { id: 'phys-exam-neuro', name: '神经系统查体', dept: '神经内科', group: '体格检查' },
    { id: 'thoracentesis', name: '胸腔穿刺', dept: '呼吸科', group: '穿刺探查' },
    { id: 'abdominocentesis', name: '腹腔穿刺', dept: '消化内科', group: '穿刺探查' },
    { id: 'bone-marrow', name: '骨髓穿刺', dept: '血液科', group: '穿刺探查' },
    { id: 'digital-rectal', name: '肛门指检', dept: '肛肠科', group: '专科检查' },
    { id: 'gyn-exam', name: '妇科内检', dept: '妇科', group: '专科检查' },
  ],
}

// 检验（取标本送实验室分析）— 检验医生负责
export const LAB_CATEGORIES = {
  blood: [
    { id: 'cbc', name: '血常规', dept: '检验科' },
    { id: 'bmp', name: '生化全套（肝功/肾功/血糖/血脂/电解质/尿酸/心肌酶）', dept: '检验科' },
    { id: 'coag', name: '凝血功能 PT/APTT/D-二聚体', dept: '检验科' },
    { id: 'hba1c', name: '糖化血红蛋白', dept: '检验科' },
    { id: 'tft', name: '甲状腺功能（甲功五项）', dept: '检验科' },
    { id: 'tumor-marker', name: '肿瘤标志物 CEA/AFP/CA125/CA199', dept: '检验科' },
    { id: 'infectious', name: '感染筛查（乙肝五项/丙肝/梅毒/艾滋）', dept: '检验科' },
    { id: 'crp', name: 'C 反应蛋白 CRP', dept: '检验科' },
    { id: 'pct', name: '降钙素原 PCT', dept: '检验科' },
    { id: 'esr', name: '血沉 ESR', dept: '检验科' },
  ],
  urine: [
    { id: 'urinalysis', name: '尿常规', dept: '检验科' },
    { id: 'urine-protein', name: '尿蛋白定量', dept: '检验科' },
  ],
  stool: [
    { id: 'stool-routine', name: '粪便常规 + 潜血', dept: '检验科' },
  ],
  microbiology: [
    { id: 'sputum-culture', name: '痰培养 + 药敏', dept: '微生物科' },
    { id: 'blood-culture', name: '血培养 + 药敏', dept: '微生物科' },
    { id: 'urine-culture', name: '尿培养 + 药敏', dept: '微生物科' },
    { id: 'covid-pcr', name: '新冠病毒核酸 PCR', dept: '微生物科' },
    { id: 'flu-pcr', name: '流感病毒核酸 PCR', dept: '微生物科' },
    { id: 'mycoplasma', name: '支原体/衣原体检测', dept: '微生物科' },
    { id: 'fungus', name: '真菌涂片', dept: '微生物科' },
    { id: 'tb-test', name: '结核杆菌检测', dept: '微生物科' },
  ],
  pathology: [
    { id: 'biopsy-para', name: '石蜡病理', dept: '病理科' },
    { id: 'biopsy-frozen', name: '冰冻病理', dept: '病理科' },
    { id: 'ihc', name: '免疫组化', dept: '病理科' },
  ],
  other: [
    { id: 'vaginal-smear', name: '白带/分泌物常规', dept: '检验科' },
    { id: 'semen', name: '精液常规', dept: '检验科' },
    { id: 'prostatic-fluid', name: '前列腺液', dept: '检验科' },
    { id: 'csf', name: '脑脊液检验', dept: '检验科' },
    { id: 'effusion', name: '胸腹水检验', dept: '检验科' },
  ],
}

// Mock 检查/检验单数据
export const mockOrders = [
  {
    id: 'ord-001', patientId: 1, doctorId: 'doc1',
    type: 'lab', category: '血常规',
    status: 'completed', result: 'WBC 7.8×10⁹/L, RBC 4.5×10¹²/L, PLT 220×10⁹/L',
    resultFile: null, notes: '急诊',
    createdAt: '2026-06-16T09:30', completedAt: '2026-06-16T10:15',
  },
  {
    id: 'ord-002', patientId: 1, doctorId: 'doc1',
    type: 'imaging', category: '头部 CT',
    status: 'completed', result: '平扫示左侧基底节区可见类圆形高密度灶，大小约 2.3×1.8cm，边界清晰。中线结构居中，脑室系统未见明显受压移位。',
    resultFile: 'CT_20260616_王建国_头部.pdf', notes: '急诊头颅 CT 排除脑出血',
    createdAt: '2026-06-16T09:35', completedAt: '2026-06-16T10:00',
  },
  {
    id: 'ord-003', patientId: 5, doctorId: 'doc1',
    type: 'lab', category: '凝血功能 PT/APTT/D-二聚体',
    status: 'completed', result: 'PT 12.8s, APTT 33.5s, TT 15.2s, Fbg 3.2g/L',
    resultFile: null, notes: '',
    createdAt: '2026-06-16T08:00', completedAt: '2026-06-16T08:45',
  },
  {
    id: 'ord-004', patientId: 2, doctorId: 'doc1',
    type: 'imaging', category: '脑 MRI',
    status: 'completed', result: '右侧顶叶可见小片状长 T1 长 T2 信号灶，FLAIR 呈高信号，考虑腔隙性脑梗死灶。',
    resultFile: 'MRI_20260616_李秀英_脑部.pdf', notes: '右侧肢体麻木原因待查',
    createdAt: '2026-06-16T07:30', completedAt: '2026-06-16T08:20',
  },
  {
    id: 'ord-005', patientId: 2, doctorId: 'doc1',
    type: 'lab', category: '生化全套',
    status: 'completed', result: 'ALT 28U/L, AST 22U/L, Cr 78μmol/L, BUN 5.2mmol/L, GLU 6.1mmol/L',
    resultFile: '生化_20260616_李秀英.pdf', notes: '',
    createdAt: '2026-06-16T07:25', completedAt: '2026-06-16T08:10',
  },
  {
    id: 'ord-006', patientId: 7, doctorId: 'doc1',
    type: 'imaging', category: '头部 CT',
    status: 'pending', result: '', resultFile: null, notes: '行走不稳待查',
    createdAt: '2026-06-16T09:00', completedAt: null,
  },
  {
    id: 'ord-007', patientId: 3, doctorId: 'doc1',
    type: 'lab', category: '肌钙蛋白',
    status: 'completed', result: 'cTnI 0.02ng/mL (<0.04)，正常范围',
    resultFile: null, notes: '',
    createdAt: '2026-06-16T06:30', completedAt: '2026-06-16T07:15',
  },
  {
    id: 'ord-008', patientId: 1, doctorId: 'doc1',
    type: 'functional', category: '心电图 ECG',
    status: 'completed', result: '窦性心律，心率 88 次/分，ST-T 未见明显异常改变。',
    resultFile: 'ECG_20260616_王建国.pdf', notes: '术前常规',
    createdAt: '2026-06-16T09:40', completedAt: '2026-06-16T09:50',
  },
  {
    id: 'ord-009', patientId: 1, doctorId: 'doc1',
    type: 'functional', category: '脑电图 EEG',
    status: 'pending', result: '', resultFile: null, notes: '癫痫鉴别',
    createdAt: '2026-06-16T09:45', completedAt: null,
  },
  {
    id: 'ord-010', patientId: 5, doctorId: 'doc1',
    type: 'endoscopy', category: '胃镜',
    status: 'pending', result: '', resultFile: null, notes: '上消化道出血待排',
    createdAt: '2026-06-16T08:30', completedAt: null,
  },
  {
    id: 'ord-011', patientId: 7, doctorId: 'doc1',
    type: 'procedure', category: '神经系统查体',
    status: 'completed', result: '神清，言语清晰，双侧瞳孔等大等圆，对光反射灵敏。肌力 V 级，肌张力正常，共济运动可。病理征未引出。',
    resultFile: null, notes: '',
    createdAt: '2026-06-16T09:10', completedAt: '2026-06-16T09:25',
  },
]

// 处方数据
export const mockPrescriptions = [
  { id: 1, patientId: 1, outpatientNo: 'M20260616001', patient: '王建国', drug: '甘露醇注射液 250ml', doctor: '张明远', date: '2026-06-16', status: 'approved', type: 'dispense' },
  { id: 2, patientId: 1, outpatientNo: 'M20260616001', patient: '王建国', drug: '氨甲环酸注射液 5ml', doctor: '张明远', date: '2026-06-16', status: 'dispensed', type: 'dispense' },
  { id: 3, patientId: 2, outpatientNo: 'M20260616002', patient: '李秀英', drug: '氯吡格雷 75mg', doctor: '张明远', date: '2026-06-16', status: 'dispensed', type: 'dispense' },
  { id: 4, patientId: 5, outpatientNo: 'M20260616005', patient: '刘伟', drug: '阿替普酶 50mg', doctor: '张明远', date: '2026-06-16', status: 'approved', type: 'dispense' },
  { id: 5, patientId: 3, outpatientNo: 'M20260616003', patient: '陈志强', drug: '阿托伐他汀 20mg', doctor: '张明远', date: '2026-06-16', status: 'returned', type: 'return' },
  { id: 6, patientId: 7, outpatientNo: 'M20260616007', patient: '周建国', drug: '倍他司汀 10mg', doctor: '张明远', date: '2026-06-16', status: 'approved', type: 'dispense' },
  { id: 7, patientId: 4, outpatientNo: 'M20260616004', patient: '赵丽华', drug: '艾司唑仑 1mg', doctor: '张明远', date: '2026-06-15', status: 'dispensed', type: 'dispense' },
  { id: 8, patientId: 8, outpatientNo: 'M20260616008', patient: '吴芳', drug: '布洛芬缓释胶囊 300mg', doctor: '张明远', date: '2026-06-16', status: 'returned', type: 'return' },
]

// 库存数据
export const mockInventory = [
  { id: 'inv-001', name: '甘露醇注射液 250ml:50g', stock: 48, unit: '瓶', price: 12.5, supplier: '华润医药' },
  { id: 'inv-002', name: '氨甲环酸注射液 5ml:0.5g', stock: 36, unit: '支', price: 8.2, supplier: '国药集团' },
  { id: 'inv-003', name: '氯吡格雷 75mg', stock: 120, unit: '盒', price: 45.0, supplier: '赛诺菲' },
  { id: 'inv-004', name: '阿替普酶 50mg', stock: 5, unit: '支', price: 580.0, supplier: '勃林格' },
  { id: 'inv-005', name: '阿托伐他汀 20mg', stock: 88, unit: '盒', price: 32.5, supplier: '辉瑞' },
  { id: 'inv-006', name: '倍他司汀 10mg', stock: 64, unit: '盒', price: 18.0, supplier: '华润医药' },
  { id: 'inv-007', name: '艾司唑仑 1mg', stock: 42, unit: '盒', price: 6.5, supplier: '国药集团' },
  { id: 'inv-008', name: '布洛芬缓释胶囊 300mg', stock: 95, unit: '盒', price: 15.0, supplier: '中美史克' },
  { id: 'inv-009', name: '硝苯地平控释片 30mg', stock: 72, unit: '盒', price: 28.0, supplier: '拜耳' },
  { id: 'inv-010', name: '二甲双胍 500mg', stock: 110, unit: '盒', price: 22.0, supplier: '国药集团' },
]

// 交易记录
export const mockTransactions = [
  { id: 'tx-001', type: '发药', drug: '甘露醇注射液 250ml:50g', qty: 2, patient: '王建国', outpatientNo: 'M20260616001', operator: '李药师', time: '2026-06-16T10:30' },
  { id: 'tx-002', type: '发药', drug: '氨甲环酸注射液 5ml:0.5g', qty: 6, patient: '王建国', outpatientNo: 'M20260616001', operator: '李药师', time: '2026-06-16T10:30' },
  { id: 'tx-003', type: '发药', drug: '氯吡格雷 75mg', qty: 1, patient: '李秀英', outpatientNo: 'M20260616002', operator: '李药师', time: '2026-06-16T09:15' },
  { id: 'tx-004', type: '退药', drug: '阿托伐他汀 20mg', qty: 1, patient: '陈志强', outpatientNo: 'M20260616003', operator: '李药师', time: '2026-06-16T08:45' },
  { id: 'tx-005', type: '发药', drug: '艾司唑仑 1mg', qty: 1, patient: '赵丽华', outpatientNo: 'M20260616004', operator: '李药师', time: '2026-06-15T16:20' },
  { id: 'tx-006', type: '退药', drug: '布洛芬缓释胶囊 300mg', qty: 1, patient: '吴芳', outpatientNo: 'M20260616008', operator: '李药师', time: '2026-06-16T11:00' },
  { id: 'tx-007', type: '入库', drug: '甘露醇注射液 250ml:50g', qty: 50, patient: '-', outpatientNo: '-', operator: '李药师', time: '2026-06-15T08:00' },
  { id: 'tx-008', type: '入库', drug: '氯吡格雷 75mg', qty: 100, patient: '-', outpatientNo: '-', operator: '李药师', time: '2026-06-14T14:30' },
]

export function getOrdersByRole(role) {
  if (role === 'lab') return mockOrders.filter(o => o.type === 'lab' && o.status === 'pending')
  if (role === 'imaging') return mockOrders.filter(o => o.type === 'imaging' && o.status === 'pending')
  return mockOrders
}
