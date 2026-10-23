// ================================================================
// 患者 Mock 数据（管理端）
// ================================================================

export interface MockPatient {
  patientId: number
  username: string
  name: string
  phone: string
  age: number
  gender: string
  allergyHistory: string
  pastHistory: string
  currentMedication: string
  enabled: boolean
  createdAt: string
}

export interface MockRegistration {
  registrationId: number
  patientId: number
  registrationNo: string
  departmentName: string
  doctorName: string
  visitDate: string
  timeSlot: string
  status: string
  feeAmount: number
  paymentMethod: string
  queueNo: string
  createdAt: string
}

export interface MockMedicalRecord {
  recordId: number
  patientId: number
  registrationId: number
  doctorName: string
  departmentName: string
  chiefComplaint: string
  presentIllness: string
  pastHistory: string
  physicalExam: string
  diagnosis: string
  treatmentAdvice: string
  aiGenerated: boolean
  doctorConfirmed: boolean
  visitTime: string
  createdAt: string
}

export const mockPatients: MockPatient[] = [
  { patientId: 1, username: 'wangxm', name: '王小明', phone: '138****0001', age: 22, gender: '男', allergyHistory: '青霉素过敏', pastHistory: '无', currentMedication: '无', enabled: true, createdAt: '2026-01-10 09:00:00' },
  { patientId: 2, username: 'lixy', name: '李秀英', phone: '138****0002', age: 58, gender: '女', allergyHistory: '无', pastHistory: '高血压、糖尿病', currentMedication: '硝苯地平、二甲双胍', enabled: true, createdAt: '2026-01-15 10:30:00' },
  { patientId: 3, username: 'zhanggq', name: '张国强', phone: '138****0003', age: 45, gender: '男', allergyHistory: '磺胺类药物过敏', pastHistory: '高脂血症', currentMedication: '阿托伐他汀', enabled: true, createdAt: '2026-02-01 08:15:00' },
  { patientId: 4, username: 'chenxr', name: '陈晓茹', phone: '138****0004', age: 34, gender: '女', allergyHistory: '无', pastHistory: '无', currentMedication: '无', enabled: true, createdAt: '2026-02-20 14:00:00' },
  { patientId: 5, username: 'liumh', name: '刘明辉', phone: '138****0005', age: 67, gender: '男', allergyHistory: '无', pastHistory: '冠心病、慢性支气管炎', currentMedication: '阿司匹林、氨氯地平', enabled: true, createdAt: '2026-03-05 11:20:00' },
  { patientId: 6, username: 'zhaolf', name: '赵丽芬', phone: '138****0006', age: 28, gender: '女', allergyHistory: '花粉过敏', pastHistory: '无', currentMedication: '无', enabled: true, createdAt: '2026-03-18 09:45:00' },
  { patientId: 7, username: 'zhoudh', name: '周大辉', phone: '138****0007', age: 52, gender: '男', allergyHistory: '无', pastHistory: '胃溃疡', currentMedication: '奥美拉唑', enabled: true, createdAt: '2026-04-01 10:00:00' },
  { patientId: 8, username: 'wujy', name: '吴静怡', phone: '138****0008', age: 19, gender: '女', allergyHistory: '海鲜过敏', pastHistory: '无', currentMedication: '无', enabled: false, createdAt: '2026-04-12 15:30:00' },
  { patientId: 9, username: 'sunwl', name: '孙伟亮', phone: '138****0009', age: 41, gender: '男', allergyHistory: '无', pastHistory: '腰椎间盘突出', currentMedication: '布洛芬（间断使用）', enabled: true, createdAt: '2026-05-05 08:30:00' },
  { patientId: 10, username: 'linj', name: '林洁', phone: '138****0010', age: 33, gender: '女', allergyHistory: '无', pastHistory: '甲状腺功能减退', currentMedication: '优甲素', enabled: true, createdAt: '2026-05-20 13:00:00' },
  { patientId: 11, username: 'huangyq', name: '黄永强', phone: '138****0011', age: 73, gender: '男', allergyHistory: '无', pastHistory: '高血压、糖尿病、脑梗后遗症', currentMedication: '硝苯地平、二甲双胍、氯吡格雷', enabled: true, createdAt: '2026-06-01 09:15:00' },
  { patientId: 12, username: 'yangxy', name: '杨晓雨', phone: '138****0012', age: 26, gender: '女', allergyHistory: '无', pastHistory: '无', currentMedication: '无', enabled: true, createdAt: '2026-06-20 10:30:00' },
]

export const mockPatientRegistrations: MockRegistration[] = [
  // 患者 1 — 王小明
  { registrationId: 1001, patientId: 1, registrationNo: 'REG202606200001', departmentName: '呼吸内科', doctorName: '张明远', visitDate: '2026-06-20', timeSlot: '08:30-09:00', status: 'COMPLETED', feeAmount: 20, paymentMethod: '在线支付', queueNo: 'A001', createdAt: '2026-06-20 07:30:00' },
  // 患者 2 — 李秀英
  { registrationId: 1002, patientId: 2, registrationNo: 'REG202606210001', departmentName: '心血管内科', doctorName: '王建国', visitDate: '2026-06-21', timeSlot: '09:00-09:30', status: 'COMPLETED', feeAmount: 20, paymentMethod: '医保', queueNo: 'B002', createdAt: '2026-06-21 07:45:00' },
  { registrationId: 1003, patientId: 2, registrationNo: 'REG202606250001', departmentName: '心血管内科', doctorName: '王建国', visitDate: '2026-06-25', timeSlot: '09:00-09:30', status: 'COMPLETED', feeAmount: 20, paymentMethod: '医保', queueNo: 'B001', createdAt: '2026-06-25 07:50:00' },
  // 患者 3 — 张国强
  { registrationId: 1004, patientId: 3, registrationNo: 'REG202606220001', departmentName: '消化内科', doctorName: '陈晓红', visitDate: '2026-06-22', timeSlot: '10:00-10:30', status: 'COMPLETED', feeAmount: 20, paymentMethod: '在线支付', queueNo: 'C003', createdAt: '2026-06-22 08:00:00' },
  { registrationId: 1005, patientId: 3, registrationNo: 'REG202606280001', departmentName: '内分泌科', doctorName: '赵丽华', visitDate: '2026-06-28', timeSlot: '08:00-08:30', status: 'COMPLETED', feeAmount: 20, paymentMethod: '在线支付', queueNo: 'D001', createdAt: '2026-06-28 07:30:00' },
  // 患者 4 — 陈晓茹
  { registrationId: 1006, patientId: 4, registrationNo: 'REG202606230001', departmentName: '神经内科', doctorName: '李慧文', visitDate: '2026-06-23', timeSlot: '14:00-14:30', status: 'COMPLETED', feeAmount: 20, paymentMethod: '现金', queueNo: 'E002', createdAt: '2026-06-23 13:00:00' },
  // 患者 5 — 刘明辉
  { registrationId: 1007, patientId: 5, registrationNo: 'REG202606240001', departmentName: '心血管内科', doctorName: '王建国', visitDate: '2026-06-24', timeSlot: '08:30-09:00', status: 'COMPLETED', feeAmount: 20, paymentMethod: '医保', queueNo: 'B003', createdAt: '2026-06-24 07:40:00' },
  { registrationId: 1008, patientId: 5, registrationNo: 'REG202607010001', departmentName: '呼吸内科', doctorName: '张明远', visitDate: '2026-07-01', timeSlot: '09:30-10:00', status: 'COMPLETED', feeAmount: 20, paymentMethod: '医保', queueNo: 'A005', createdAt: '2026-07-01 08:00:00' },
  // 患者 7 — 周大辉
  { registrationId: 1009, patientId: 7, registrationNo: 'REG202606260001', departmentName: '消化内科', doctorName: '陈晓红', visitDate: '2026-06-26', timeSlot: '10:30-11:00', status: 'COMPLETED', feeAmount: 20, paymentMethod: '在线支付', queueNo: 'C004', createdAt: '2026-06-26 08:15:00' },
  // 患者 9 — 孙伟亮
  { registrationId: 1010, patientId: 9, registrationNo: 'REG202606270001', departmentName: '神经内科', doctorName: '李慧文', visitDate: '2026-06-27', timeSlot: '15:00-15:30', status: 'COMPLETED', feeAmount: 20, paymentMethod: '医保', queueNo: 'E003', createdAt: '2026-06-27 13:30:00' },
  // 患者 10 — 林洁
  { registrationId: 1011, patientId: 10, registrationNo: 'REG202606290001', departmentName: '内分泌科', doctorName: '赵丽华', visitDate: '2026-06-29', timeSlot: '08:00-08:30', status: 'COMPLETED', feeAmount: 20, paymentMethod: '在线支付', queueNo: 'D002', createdAt: '2026-06-29 07:30:00' },
  // 患者 11 — 黄永强
  { registrationId: 1012, patientId: 11, registrationNo: 'REG202606300001', departmentName: '心血管内科', doctorName: '王建国', visitDate: '2026-06-30', timeSlot: '08:00-08:30', status: 'COMPLETED', feeAmount: 20, paymentMethod: '医保', queueNo: 'B004', createdAt: '2026-06-30 07:20:00' },
  { registrationId: 1013, patientId: 11, registrationNo: 'REG202607020001', departmentName: '神经内科', doctorName: '李慧文', visitDate: '2026-07-02', timeSlot: '14:00-14:30', status: 'PENDING', feeAmount: 20, paymentMethod: '医保', queueNo: 'E005', createdAt: '2026-07-02 08:00:00' },
  // 患者 12 — 杨晓雨
  { registrationId: 1014, patientId: 12, registrationNo: 'REG202607030001', departmentName: '呼吸内科', doctorName: '张明远', visitDate: '2026-07-03', timeSlot: '09:00-09:30', status: 'PENDING', feeAmount: 20, paymentMethod: '在线支付', queueNo: 'A008', createdAt: '2026-07-03 07:45:00' },
  // 新增本月（6月）注册患者少量挂号
  { registrationId: 1015, patientId: 12, registrationNo: 'REG202607030002', departmentName: '呼吸内科', doctorName: '张明远', visitDate: '2026-07-03', timeSlot: '10:00-10:30', status: 'IN_PROGRESS', feeAmount: 20, paymentMethod: '在线支付', queueNo: 'A009', createdAt: '2026-07-03 08:00:00' },
]

export const mockExamOrders = [
  // 患者 1 — 王小明
  { orderId: 1, patientId: 1, orderNo: 'EXO20260620001', itemName: '胸部 X 光', category: '放射', doctorName: '张明远', status: 'COMPLETED', result: '双肺纹理增粗，未见实质性病变', createdAt: '2026-06-20 09:15:00' },
  { orderId: 2, patientId: 1, orderNo: 'EXO20260620002', itemName: '血常规', category: '检验', doctorName: '张明远', status: 'COMPLETED', result: '白细胞 11.2×10⁹/L ↑，中性粒细胞 75% ↑', createdAt: '2026-06-20 09:20:00' },
  // 患者 2 — 李秀英
  { orderId: 3, patientId: 2, orderNo: 'EXO20260621001', itemName: '动态血压监测', category: '心电', doctorName: '王建国', status: 'COMPLETED', result: '24h 平均血压 142/92mmHg', createdAt: '2026-06-21 09:40:00' },
  { orderId: 4, patientId: 2, orderNo: 'EXO20260621002', itemName: '糖化血红蛋白', category: '检验', doctorName: '王建国', status: 'COMPLETED', result: 'HbA1c 7.2% ↑', createdAt: '2026-06-21 09:45:00' },
  { orderId: 5, patientId: 2, orderNo: 'EXO20260625001', itemName: '血脂四项', category: '检验', doctorName: '王建国', status: 'COMPLETED', result: 'LDL-C 3.1mmol/L，TG 1.8mmol/L', createdAt: '2026-06-25 09:40:00' },
  // 患者 3 — 张国强
  { orderId: 6, patientId: 3, orderNo: 'EXO20260622001', itemName: '胃镜', category: '内镜', doctorName: '陈晓红', status: 'COMPLETED', result: '食管下段黏膜充血，贲门开闭正常', createdAt: '2026-06-22 10:45:00' },
  { orderId: 7, patientId: 3, orderNo: 'EXO20260628001', itemName: '血脂全套', category: '检验', doctorName: '赵丽华', status: 'COMPLETED', result: 'TC 6.2mmol/L ↑，LDL-C 4.0mmol/L ↑', createdAt: '2026-06-28 08:45:00' },
  // 患者 4 — 陈晓茹
  { orderId: 8, patientId: 4, orderNo: 'EXO20260623001', itemName: '头颅 CT', category: '放射', doctorName: '李慧文', status: 'COMPLETED', result: '颅脑 CT 平扫未见明显异常', createdAt: '2026-06-23 14:45:00' },
  // 患者 5 — 刘明辉
  { orderId: 9, patientId: 5, orderNo: 'EXO20260624001', itemName: '心脏超声', category: '超声', doctorName: '王建国', status: 'COMPLETED', result: 'LVEF 48%，左室壁节段性运动异常', createdAt: '2026-06-24 09:20:00' },
  { orderId: 10, patientId: 5, orderNo: 'EXO20260624002', itemName: 'BNP', category: '检验', doctorName: '王建国', status: 'COMPLETED', result: 'BNP 586pg/mL ↑', createdAt: '2026-06-24 09:25:00' },
  { orderId: 11, patientId: 5, orderNo: 'EXO20260701001', itemName: '胸部 CT', category: '放射', doctorName: '张明远', status: 'PENDING', result: '', createdAt: '2026-07-01 09:00:00' },
  // 患者 7 — 周大辉
  { orderId: 12, patientId: 7, orderNo: 'EXO20260626001', itemName: '大便潜血', category: '检验', doctorName: '陈晓红', status: 'COMPLETED', result: '阳性（+）', createdAt: '2026-06-26 11:15:00' },
  { orderId: 13, patientId: 7, orderNo: 'EXO20260626002', itemName: '急诊胃镜', category: '内镜', doctorName: '陈晓红', status: 'COMPLETED', result: '胃窦部可见 0.8cm 溃疡，伴活动性出血', createdAt: '2026-06-26 13:00:00' },
  // 患者 9 — 孙伟亮
  { orderId: 14, patientId: 9, orderNo: 'EXO20260627001', itemName: '腰椎 MRI', category: '放射', doctorName: '李慧文', status: 'COMPLETED', result: 'L4/L5 椎间盘突出，压迫右侧神经根', createdAt: '2026-06-27 15:45:00' },
  // 患者 10 — 林洁
  { orderId: 15, patientId: 10, orderNo: 'EXO20260629001', itemName: '甲功五项', category: '检验', doctorName: '赵丽华', status: 'COMPLETED', result: 'TSH 8.5mIU/L ↑，FT4 10.2pmol/L ↓', createdAt: '2026-06-29 08:45:00' },
  // 患者 11 — 黄永强
  { orderId: 16, patientId: 11, orderNo: 'EXO20260630001', itemName: '头颅 MRI', category: '放射', doctorName: '王建国', status: 'COMPLETED', result: '左侧基底节区陈旧性梗死灶', createdAt: '2026-06-30 08:45:00' },
  { orderId: 17, patientId: 11, orderNo: 'EXO20260630002', itemName: '颈动脉超声', category: '超声', doctorName: '王建国', status: 'COMPLETED', result: '双侧颈动脉内膜增厚，左侧斑块形成', createdAt: '2026-06-30 09:00:00' },
]

// 处方级 Mock 数据（每个处方包含多条药品明细）
export interface MockPrescription {
  prescriptionId: number
  patientId: number
  prescriptionNo: string
  diagnosis: string
  doctorName: string
  doctorTitle: string
  departmentName: string
  status: string
  createdAt: string
  items: MockPrescriptionItem[]
}

export interface MockPrescriptionItem {
  itemId: number
  drugName: string
  specification: string
  dosage: string
  frequency: string
  usageMethod: string
  quantity: string
  notes?: string
}

export const mockPrescriptions: MockPrescription[] = [
  // 患者 1 — 王小明 — 呼吸内科 张明远
  {
    prescriptionId: 1, patientId: 1, prescriptionNo: 'RX20260620001',
    diagnosis: '急性上呼吸道感染', doctorName: '张明远', doctorTitle: '副主任医师', departmentName: '呼吸内科',
    status: 'DISPENSED', createdAt: '2026-06-20 09:35:00',
    items: [
      { itemId: 101, drugName: '阿奇霉素胶囊', specification: '0.25g*6粒', dosage: '0.5g', frequency: '每日 1 次', usageMethod: '口服', quantity: '2 盒', notes: '饭后服用' },
      { itemId: 102, drugName: '布洛芬片', specification: '0.2g*12片', dosage: '0.4g', frequency: 'prn', usageMethod: '口服', quantity: '1 盒', notes: '发热>38.5℃时服用' },
      { itemId: 103, drugName: '复方甘草口服溶液', specification: '100ml/瓶', dosage: '10ml', frequency: '每日 3 次', usageMethod: '口服', quantity: '1 瓶' },
    ],
  },
  // 患者 2 — 李秀英 — 心血管内科 王建国
  {
    prescriptionId: 2, patientId: 2, prescriptionNo: 'RX20260621001',
    diagnosis: '高血压病 2 级', doctorName: '王建国', doctorTitle: '主任医师', departmentName: '心血管内科',
    status: 'DISPENSED', createdAt: '2026-06-21 09:50:00',
    items: [
      { itemId: 201, drugName: '硝苯地平缓释片', specification: '30mg*7片', dosage: '30mg', frequency: '每日 1 次', usageMethod: '口服', quantity: '4 盒' },
      { itemId: 202, drugName: '二甲双胍片', specification: '0.5g*20片', dosage: '0.5g', frequency: '每日 2 次', usageMethod: '口服', quantity: '3 盒', notes: '餐后服用' },
    ],
  },
  {
    prescriptionId: 3, patientId: 2, prescriptionNo: 'RX20260625001',
    diagnosis: '高血压复诊', doctorName: '王建国', doctorTitle: '主任医师', departmentName: '心血管内科',
    status: 'DISPENSED', createdAt: '2026-06-25 10:00:00',
    items: [
      { itemId: 301, drugName: '硝苯地平缓释片', specification: '30mg*7片', dosage: '30mg', frequency: '每日 1 次', usageMethod: '口服', quantity: '2 盒' },
      { itemId: 302, drugName: '阿司匹林肠溶片', specification: '100mg*30片', dosage: '100mg', frequency: '每日 1 次', usageMethod: '口服', quantity: '1 盒', notes: '早餐前服用' },
    ],
  },
  // 患者 3 — 张国强 — 消化内科 陈晓红
  {
    prescriptionId: 4, patientId: 3, prescriptionNo: 'RX20260622001',
    diagnosis: '胃食管反流病', doctorName: '陈晓红', doctorTitle: '副主任医师', departmentName: '消化内科',
    status: 'DISPENSED', createdAt: '2026-06-22 10:50:00',
    items: [
      { itemId: 401, drugName: '奥美拉唑肠溶胶囊', specification: '20mg*7粒', dosage: '20mg', frequency: '每日 1 次', usageMethod: '口服', quantity: '2 盒', notes: '早餐前 30 分钟服用' },
      { itemId: 402, drugName: '多潘立酮片', specification: '10mg*20片', dosage: '10mg', frequency: '每日 3 次', usageMethod: '口服', quantity: '1 盒', notes: '餐前 15 分钟服用' },
    ],
  },
  // 患者 3 — 张国强 — 内分泌科 赵丽华
  {
    prescriptionId: 5, patientId: 3, prescriptionNo: 'RX20260628001',
    diagnosis: '混合型高脂血症', doctorName: '赵丽华', doctorTitle: '副主任医师', departmentName: '内分泌科',
    status: 'DISPENSED', createdAt: '2026-06-28 08:50:00',
    items: [
      { itemId: 501, drugName: '阿托伐他汀钙片', specification: '20mg*7片', dosage: '20mg', frequency: '每日 1 次', usageMethod: '口服', quantity: '4 盒', notes: '睡前服用' },
    ],
  },
  // 患者 4 — 陈晓茹 — 神经内科 李慧文
  {
    prescriptionId: 6, patientId: 4, prescriptionNo: 'RX20260623001',
    diagnosis: '偏头痛（无先兆型）', doctorName: '李慧文', doctorTitle: '主任医师', departmentName: '神经内科',
    status: 'DISPENSED', createdAt: '2026-06-23 14:50:00',
    items: [
      { itemId: 601, drugName: '普萘洛尔片', specification: '10mg*20片', dosage: '10mg', frequency: '每日 2 次', usageMethod: '口服', quantity: '2 盒' },
    ],
  },
  // 患者 5 — 刘明辉 — 心血管内科 王建国
  {
    prescriptionId: 7, patientId: 5, prescriptionNo: 'RX20260624001',
    diagnosis: '慢性心力衰竭（NYHA II 级）', doctorName: '王建国', doctorTitle: '主任医师', departmentName: '心血管内科',
    status: 'DISPENSED', createdAt: '2026-06-24 09:50:00',
    items: [
      { itemId: 701, drugName: '呋塞米片', specification: '20mg*10片', dosage: '20mg', frequency: '每日 1 次', usageMethod: '口服', quantity: '3 盒', notes: '晨起服用' },
      { itemId: 702, drugName: '螺内酯片', specification: '20mg*20片', dosage: '20mg', frequency: '每日 1 次', usageMethod: '口服', quantity: '2 盒' },
    ],
  },
  // 患者 7 — 周大辉 — 消化内科 陈晓红
  {
    prescriptionId: 8, patientId: 7, prescriptionNo: 'RX20260626001',
    diagnosis: '消化性溃疡伴出血', doctorName: '陈晓红', doctorTitle: '副主任医师', departmentName: '消化内科',
    status: 'DISPENSED', createdAt: '2026-06-26 11:30:00',
    items: [
      { itemId: 801, drugName: '奥美拉唑注射液', specification: '40mg/支', dosage: '40mg', frequency: '每日 1 次', usageMethod: '静脉注射', quantity: '3 支' },
      { itemId: 802, drugName: '硫糖铝混悬液', specification: '120ml/瓶', dosage: '10ml', frequency: '每日 3 次', usageMethod: '口服', quantity: '2 瓶', notes: '餐前服用' },
    ],
  },
  // 患者 9 — 孙伟亮 — 神经内科 李慧文
  {
    prescriptionId: 9, patientId: 9, prescriptionNo: 'RX20260627001',
    diagnosis: '腰椎间盘突出症', doctorName: '李慧文', doctorTitle: '主任医师', departmentName: '神经内科',
    status: 'DISPENSED', createdAt: '2026-06-27 15:50:00',
    items: [
      { itemId: 901, drugName: '布洛芬缓释胶囊', specification: '0.3g*10粒', dosage: '0.3g', frequency: 'prn', usageMethod: '口服', quantity: '2 盒', notes: '疼痛时服用' },
    ],
  },
  // 患者 10 — 林洁 — 内分泌科 赵丽华
  {
    prescriptionId: 10, patientId: 10, prescriptionNo: 'RX20260629001',
    diagnosis: '甲状腺功能减退症', doctorName: '赵丽华', doctorTitle: '副主任医师', departmentName: '内分泌科',
    status: 'DISPENSED', createdAt: '2026-06-29 08:50:00',
    items: [
      { itemId: 1001, drugName: '左甲状腺素钠片', specification: '75μg*28片', dosage: '75μg', frequency: '每日 1 次', usageMethod: '口服', quantity: '2 盒', notes: '早餐前 30 分钟空腹服用' },
    ],
  },
  // 患者 11 — 黄永强 — 心血管内科 王建国
  {
    prescriptionId: 11, patientId: 11, prescriptionNo: 'RX20260630001',
    diagnosis: '脑梗死恢复期', doctorName: '王建国', doctorTitle: '主任医师', departmentName: '心血管内科',
    status: 'DISPENSED', createdAt: '2026-06-30 08:55:00',
    items: [
      { itemId: 1101, drugName: '氯吡格雷片', specification: '75mg*7片', dosage: '75mg', frequency: '每日 1 次', usageMethod: '口服', quantity: '4 盒' },
      { itemId: 1102, drugName: '阿托伐他汀钙片', specification: '20mg*7片', dosage: '20mg', frequency: '每日 1 次', usageMethod: '口服', quantity: '4 盒', notes: '睡前服用' },
    ],
  },
]

export const mockPatientMedicalRecords: MockMedicalRecord[] = [
  // 患者 1 — 王小明
  { recordId: 1, patientId: 1, registrationId: 1001, doctorName: '张明远', departmentName: '呼吸内科', chiefComplaint: '咳嗽、咳痰 3 天，发热 1 天', presentIllness: '患者 3 天前受凉后出现咳嗽、咳白色粘痰，伴咽痛，1 天前出现发热，体温最高 38.5℃', pastHistory: '既往体健，青霉素过敏', physicalExam: 'T 38.2℃，咽部充血，双肺呼吸音粗，未闻及干湿性啰音', diagnosis: '急性上呼吸道感染', treatmentAdvice: '1. 多饮水，注意休息 2. 口服阿奇霉素 3 天 3. 发热超过 38.5℃ 时口服布洛芬', aiGenerated: false, doctorConfirmed: true, visitTime: '2026-06-20 09:00:00', createdAt: '2026-06-20 09:30:00' },
  // 患者 2 — 李秀英
  { recordId: 2, patientId: 2, registrationId: 1002, doctorName: '王建国', departmentName: '心血管内科', chiefComplaint: '头晕、头痛 1 周，血压控制不佳', presentIllness: '患者高血压病史 8 年，近 1 周自觉头晕、头痛，自测血压 150-160/95-100mmHg', pastHistory: '高血压 8 年，糖尿病 3 年', physicalExam: 'BP 155/98mmHg，HR 78 次/分，心肺听诊无明显异常', diagnosis: '高血压病 2 级（中危组）', treatmentAdvice: '1. 硝苯地平缓释片 30mg qd 2. 监测血压每日 2 次 3. 低盐低脂饮食', aiGenerated: true, doctorConfirmed: true, visitTime: '2026-06-21 09:30:00', createdAt: '2026-06-21 10:00:00' },
  { recordId: 3, patientId: 2, registrationId: 1003, doctorName: '王建国', departmentName: '心血管内科', chiefComplaint: '高血压复诊，血压控制可', presentIllness: '患者规律服药，自测血压 130-140/85-90mmHg，无特殊不适', pastHistory: '高血压、糖尿病', physicalExam: 'BP 135/88mmHg，HR 76 次/分', diagnosis: '高血压病 2 级（血压控制可）', treatmentAdvice: '1. 继续原方案治疗 2. 定期复查', aiGenerated: true, doctorConfirmed: true, visitTime: '2026-06-25 09:30:00', createdAt: '2026-06-25 10:00:00' },
  // 患者 3 — 张国强
  { recordId: 4, patientId: 3, registrationId: 1004, doctorName: '陈晓红', departmentName: '消化内科', chiefComplaint: '上腹痛、反酸 2 周', presentIllness: '患者近 2 周反复出现上腹部隐痛，伴反酸、烧心，进食后加重', pastHistory: '高脂血症', physicalExam: '上腹部轻度压痛，无反跳痛，Murphy 征阴性', diagnosis: '胃食管反流病', treatmentAdvice: '1. 奥美拉唑 20mg qd 2. 促动力药物 3. 少食多餐，避免辛辣刺激食物', aiGenerated: false, doctorConfirmed: true, visitTime: '2026-06-22 10:30:00', createdAt: '2026-06-22 11:00:00' },
  { recordId: 5, patientId: 3, registrationId: 1005, doctorName: '赵丽华', departmentName: '内分泌科', chiefComplaint: '体检发现血脂异常 1 月', presentIllness: '患者 1 月前体检发现 LDL-C 4.2mmol/L，总胆固醇 6.8mmol/L', pastHistory: '高脂血症', physicalExam: 'BMI 27.5，心肺听诊无异常', diagnosis: '混合型高脂血症', treatmentAdvice: '1. 阿托伐他汀 20mg qn 2. 低脂饮食 3. 1 月后复查血脂', aiGenerated: true, doctorConfirmed: true, visitTime: '2026-06-28 08:30:00', createdAt: '2026-06-28 09:00:00' },
  // 患者 4 — 陈晓茹
  { recordId: 6, patientId: 4, registrationId: 1006, doctorName: '李慧文', departmentName: '神经内科', chiefComplaint: '偏头痛 3 年，加重 1 周', presentIllness: '患者反复发作性头痛 3 年，每月发作 2-3 次，近 1 周发作频繁，伴恶心、畏光', pastHistory: '无', physicalExam: '神经系统检查未见阳性体征', diagnosis: '偏头痛（无先兆型）', treatmentAdvice: '1. 急性期：布洛芬 400mg 口服 2. 预防：普萘洛尔 20mg bid 3. 记录头痛日记', aiGenerated: false, doctorConfirmed: true, visitTime: '2026-06-23 14:30:00', createdAt: '2026-06-23 15:00:00' },
  // 患者 5 — 刘明辉
  { recordId: 7, patientId: 5, registrationId: 1007, doctorName: '王建国', departmentName: '心血管内科', chiefComplaint: '胸闷、气短 3 天', presentIllness: '患者近 3 天活动后出现胸闷、气短，休息后可缓解，夜间不能平卧', pastHistory: '冠心病 5 年，慢性支气管炎', physicalExam: 'BP 140/90mmHg，双肺底可闻及湿啰音，下肢轻度水肿', diagnosis: '慢性心力衰竭（NYHA II 级）', treatmentAdvice: '1. 呋塞米 20mg qd 2. 监测体重、尿量 3. 低盐饮食，限制水摄入', aiGenerated: true, doctorConfirmed: true, visitTime: '2026-06-24 09:00:00', createdAt: '2026-06-24 09:45:00' },
  // 患者 7 — 周大辉
  { recordId: 8, patientId: 7, registrationId: 1009, doctorName: '陈晓红', departmentName: '消化内科', chiefComplaint: '胃痛、黑便 2 天', presentIllness: '患者近 2 天上腹痛加重，伴黑便、乏力，有胃溃疡病史', pastHistory: '胃溃疡', physicalExam: '上腹部压痛，大便潜血阳性，Hb 100g/L', diagnosis: '消化性溃疡伴出血', treatmentAdvice: '1. 急诊胃镜检查 2. 奥美拉唑 40mg iv qd 3. 禁食，补液 4. 必要时输血', aiGenerated: false, doctorConfirmed: true, visitTime: '2026-06-26 11:00:00', createdAt: '2026-06-26 11:30:00' },
  // 患者 9 — 孙伟亮
  { recordId: 9, patientId: 9, registrationId: 1010, doctorName: '李慧文', departmentName: '神经内科', chiefComplaint: '腰痛伴右下肢放射痛 1 月', presentIllness: '患者 1 月前搬重物后出现腰痛，伴右下肢放射痛，咳嗽、用力时加重', pastHistory: '腰椎间盘突出', physicalExam: '腰椎 L4/L5 棘突旁压痛，右下肢直腿抬高试验阳性（40°）', diagnosis: '腰椎间盘突出症（L4/L5）', treatmentAdvice: '1. 卧床休息 2. 布洛芬 400mg prn 3. 物理治疗 4. 如无效考虑 MRI 检查', aiGenerated: true, doctorConfirmed: true, visitTime: '2026-06-27 15:30:00', createdAt: '2026-06-27 16:00:00' },
  // 患者 10 — 林洁
  { recordId: 10, patientId: 10, registrationId: 1011, doctorName: '赵丽华', departmentName: '内分泌科', chiefComplaint: '乏力、怕冷 2 月，甲减复诊', presentIllness: '患者甲减病史 1 年，服用优甲素治疗，近 2 月仍感乏力、怕冷', pastHistory: '甲状腺功能减退', physicalExam: '甲状腺 II 度肿大，质软，HR 62 次/分', diagnosis: '甲状腺功能减退症（剂量调整中）', treatmentAdvice: '1. 优甲素加量至 75μg qd 2. 4 周后复查甲功 3. 定期随诊', aiGenerated: false, doctorConfirmed: true, visitTime: '2026-06-29 08:30:00', createdAt: '2026-06-29 09:00:00' },
  // 患者 11 — 黄永强
  { recordId: 11, patientId: 11, registrationId: 1012, doctorName: '王建国', departmentName: '心血管内科', chiefComplaint: '头晕伴左侧肢体麻木 1 周', presentIllness: '患者脑梗后 2 年，近 1 周出现头晕，左侧肢体麻木感，无口齿不清', pastHistory: '高血压、糖尿病、脑梗后遗症', physicalExam: 'BP 145/92mmHg，左侧肢体肌力 4 级，感觉减退', diagnosis: '脑梗死恢复期', treatmentAdvice: '1. 氯吡格雷 75mg qd 2. 阿托伐他汀 20mg qn 3. 控制血压、血糖 4. 康复理疗', aiGenerated: true, doctorConfirmed: true, visitTime: '2026-06-30 08:30:00', createdAt: '2026-06-30 09:00:00' },
]
