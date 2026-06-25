// ================================================================
// 管理端 Mock 数据
// ================================================================

import type { RbacMenu, StatisticsOverview, DoctorRanking, DepartmentStats, PharmacyStats } from '@/types'

// ─── 用户数据 ───
export const mockUsers = [
  { id: 1, name: '张伟', account: 'zhangwei', role: '超级管理员', phone: '138****0001', status: 'active', createdAt: '2026-01-15' },
  { id: 2, name: '李娜', account: 'lina', role: '系统管理员', phone: '138****0002', status: 'active', createdAt: '2026-01-15' },
  { id: 3, name: '王强', account: 'wangqiang', role: '运营管理员', phone: '138****0003', status: 'active', createdAt: '2026-02-20' },
  { id: 4, name: '赵敏', account: 'zhaomin', role: '运营管理员', phone: '138****0004', status: 'inactive', createdAt: '2026-03-10' },
  { id: 5, name: '陈波', account: 'chenbo', role: '审计管理员', phone: '138****0005', status: 'active', createdAt: '2026-03-15' },
  { id: 6, name: '刘芳', account: 'liufang', role: '系统管理员', phone: '138****0006', status: 'active', createdAt: '2026-04-01' },
  { id: 7, name: '孙鹏', account: 'sunpeng', role: '运营管理员', phone: '138****0007', status: 'inactive', createdAt: '2026-04-20' },
  { id: 8, name: '周婷', account: 'zhouting', role: '审计管理员', phone: '138****0008', status: 'active', createdAt: '2026-05-05' },
]

// ─── 医生数据 ───
export const mockDoctors = [
  { id: 'd-001', name: '张明远', dept: '神经内科', title: '主任医师', specialty: '脑血管病、帕金森病、癫痫', status: 'active' },
  { id: 'd-002', name: '李慧文', dept: '神经内科', title: '副主任医师', specialty: '头痛、眩晕、睡眠障碍', status: 'active' },
  { id: 'd-003', name: '王建国', dept: '心血管内科', title: '主任医师', specialty: '冠心病、高血压、心律失常', status: 'active' },
  { id: 'd-004', name: '陈晓红', dept: '呼吸内科', title: '副主任医师', specialty: '慢性阻塞性肺病、哮喘', status: 'active' },
  { id: 'd-005', name: '刘志强', dept: '消化内科', title: '主治医师', specialty: '胃肠疾病、肝胆疾病', status: 'active' },
  { id: 'd-006', name: '赵丽华', dept: '内分泌科', title: '副主任医师', specialty: '糖尿病、甲状腺疾病', status: 'active' },
  { id: 'd-007', name: '孙明', dept: '神经内科', title: '主治医师', specialty: '脑血管介入治疗', status: 'inactive' },
  { id: 'd-008', name: '吴芳', dept: '心血管内科', title: '主治医师', specialty: '心力衰竭、心肌病', status: 'active' },
  { id: 'd-009', name: '郑伟', dept: '影像科', title: '副主任医师', specialty: '影像诊断、神经影像', status: 'active' },
  { id: 'd-010', name: '黄婷', dept: '检验科', title: '主管检验师', specialty: '临床检验诊断', status: 'active' },
]

// ─── 科室数据 ───
export const mockDepartments = [
  { id: 'dept-001', name: '神经内科', parent: '内科', intro: '诊治脑血管疾病、神经系统退行性疾病等', status: 'active' },
  { id: 'dept-002', name: '心血管内科', parent: '内科', intro: '诊治冠心病、高血压、心律失常等心血管疾病', status: 'active' },
  { id: 'dept-003', name: '呼吸内科', parent: '内科', intro: '诊治呼吸系统常见病及疑难病', status: 'active' },
  { id: 'dept-004', name: '消化内科', parent: '内科', intro: '诊治食管、胃、肠、肝、胆等消化系统疾病', status: 'active' },
  { id: 'dept-005', name: '内分泌科', parent: '内科', intro: '诊治糖尿病、甲状腺疾病等内分泌代谢疾病', status: 'active' },
  { id: 'dept-006', name: '影像科', parent: '医技科室', intro: '提供 X 线、CT、MRI、超声等影像检查服务', status: 'active' },
  { id: 'dept-007', name: '检验科', parent: '医技科室', intro: '开展临床血液学、生化、免疫等检验项目', status: 'active' },
  { id: 'dept-008', name: '药房', parent: '医技科室', intro: '负责药品调配、发放及用药咨询', status: 'active' },
  { id: 'dept-009', name: '康复理疗科', parent: '临床科室', intro: '为患者提供物理治疗、康复训练', status: 'inactive' },
  { id: 'dept-010', name: '心理咨询科', parent: '临床科室', intro: '提供心理评估、心理咨询和治疗', status: 'active' },
]

// ─── 排班数据（覆盖 2026-06-16 周一 ~ 06-22 周日 一整周） ───
export const mockSchedules = [
  // ─── 周一 06-16 ───
  { id: 'sch-001', dept: '神经内科', doctor: '张明远', date: '2026-06-16', timeSlot: '08:00-12:00', maxCount: 20, booked: 8,  status: 'active' },
  { id: 'sch-002', dept: '心血管内科', doctor: '王建国', date: '2026-06-16', timeSlot: '08:00-12:00', maxCount: 20, booked: 18, status: 'active' },
  { id: 'sch-003', dept: '呼吸内科', doctor: '陈晓红', date: '2026-06-16', timeSlot: '08:00-12:00', maxCount: 15, booked: 6,  status: 'active' },
  { id: 'sch-004', dept: '神经内科', doctor: '李慧文', date: '2026-06-16', timeSlot: '13:00-17:00', maxCount: 15, booked: 9,  status: 'active' },
  { id: 'sch-005', dept: '消化内科', doctor: '刘志强', date: '2026-06-16', timeSlot: '13:00-17:00', maxCount: 12, booked: 4,  status: 'active' },

  // ─── 周二 06-17 ───
  { id: 'sch-006', dept: '神经内科', doctor: '张明远', date: '2026-06-17', timeSlot: '08:00-12:00', maxCount: 20, booked: 14, status: 'active' },
  { id: 'sch-007', dept: '心血管内科', doctor: '王建国', date: '2026-06-17', timeSlot: '08:00-12:00', maxCount: 20, booked: 20, status: 'active' },
  { id: 'sch-008', dept: '内分泌科', doctor: '赵丽华', date: '2026-06-17', timeSlot: '08:00-12:00', maxCount: 15, booked: 5,  status: 'active' },
  { id: 'sch-009', dept: '消化内科', doctor: '刘志强', date: '2026-06-17', timeSlot: '08:00-12:00', maxCount: 12, booked: 7,  status: 'active' },
  { id: 'sch-010', dept: '心血管内科', doctor: '吴芳', date: '2026-06-17', timeSlot: '13:00-17:00', maxCount: 12, booked: 3,  status: 'active' },
  { id: 'sch-011', dept: '内分泌科', doctor: '赵丽华', date: '2026-06-17', timeSlot: '13:00-17:00', maxCount: 15, booked: 11, status: 'active' },

  // ─── 周三 06-18 ───
  { id: 'sch-012', dept: '心血管内科', doctor: '王建国', date: '2026-06-18', timeSlot: '08:00-12:00', maxCount: 20, booked: 16, status: 'active' },
  { id: 'sch-013', dept: '内分泌科', doctor: '赵丽华', date: '2026-06-18', timeSlot: '08:00-12:00', maxCount: 15, booked: 6,  status: 'active' },
  { id: 'sch-014', dept: '呼吸内科', doctor: '陈晓红', date: '2026-06-18', timeSlot: '13:00-17:00', maxCount: 15, booked: 10, status: 'active' },

  // ─── 周四 06-19 ───
  { id: 'sch-015', dept: '心血管内科', doctor: '王建国', date: '2026-06-19', timeSlot: '08:00-12:00', maxCount: 20, booked: 12, status: 'active' },
  { id: 'sch-016', dept: '消化内科', doctor: '刘志强', date: '2026-06-19', timeSlot: '08:00-12:00', maxCount: 12, booked: 5,  status: 'active' },
  { id: 'sch-017', dept: '神经内科', doctor: '张明远', date: '2026-06-19', timeSlot: '13:00-17:00', maxCount: 20, booked: 9,  status: 'active' },
  { id: 'sch-018', dept: '心血管内科', doctor: '吴芳', date: '2026-06-19', timeSlot: '13:00-17:00', maxCount: 12, booked: 6,  status: 'active' },

  // ─── 周五 06-20 ───
  { id: 'sch-019', dept: '神经内科', doctor: '张明远', date: '2026-06-20', timeSlot: '08:00-12:00', maxCount: 20, booked: 17, status: 'active' },
  { id: 'sch-020', dept: '心血管内科', doctor: '王建国', date: '2026-06-20', timeSlot: '08:00-12:00', maxCount: 20, booked: 14, status: 'active' },
  { id: 'sch-021', dept: '呼吸内科', doctor: '陈晓红', date: '2026-06-20', timeSlot: '08:00-12:00', maxCount: 15, booked: 8,  status: 'active' },
  { id: 'sch-022', dept: '神经内科', doctor: '李慧文', date: '2026-06-20', timeSlot: '13:00-17:00', maxCount: 15, booked: 7,  status: 'active' },
  { id: 'sch-023', dept: '内分泌科', doctor: '赵丽华', date: '2026-06-20', timeSlot: '13:00-17:00', maxCount: 15, booked: 11, status: 'active' },

  // ─── 周六 06-21 ───
  { id: 'sch-024', dept: '神经内科', doctor: '李慧文', date: '2026-06-21', timeSlot: '08:00-12:00', maxCount: 15, booked: 9,  status: 'active' },
  { id: 'sch-025', dept: '神经内科', doctor: '孙明', date: '2026-06-21', timeSlot: '08:00-12:00', maxCount: 10, booked: 0,  status: 'inactive' },

  // ─── 周日 06-22 ───
  { id: 'sch-026', dept: '呼吸内科', doctor: '陈晓红', date: '2026-06-22', timeSlot: '08:00-12:00', maxCount: 10, booked: 4,  status: 'active' },
]

// ─── 药品数据 ───
export const mockDrugs = [
  { id: 'drug-001', name: '甘露醇注射液', spec: '250ml:50g', usage: '静脉滴注，按病情调整剂量', taboo: '肾功能不全者慎用', note: '需避光保存', stock: 48, unit: '瓶' },
  { id: 'drug-002', name: '氨甲环酸注射液', spec: '5ml:0.5g', usage: '静脉注射或滴注', taboo: '血栓性疾病患者禁用', note: '与青霉素类存在配伍禁忌', stock: 36, unit: '支' },
  { id: 'drug-003', name: '氯吡格雷', spec: '75mg×28片', usage: '口服，每日一次', taboo: '活动性出血患者禁用', note: '手术前需停药 5 天', stock: 120, unit: '盒' },
  { id: 'drug-004', name: '阿替普酶', spec: '50mg/支', usage: '静脉推注+滴注', taboo: '颅内出血史患者禁用', note: '急性脑梗死 4.5h 内使用', stock: 5, unit: '支' },
  { id: 'drug-005', name: '阿托伐他汀', spec: '20mg×14片', usage: '口服，每日一次', taboo: '活动性肝病禁用', note: '用药期间应监测肝功能', stock: 88, unit: '盒' },
  { id: 'drug-006', name: '硝苯地平控释片', spec: '30mg×12片', usage: '口服，每日一次', taboo: '低血压患者慎用', note: '不可掰开服用', stock: 72, unit: '盒' },
  { id: 'drug-007', name: '二甲双胍', spec: '500mg×30片', usage: '口服，每日 2-3 次', taboo: '肾功能严重不全禁用', note: '需随餐服用', stock: 110, unit: '盒' },
  { id: 'drug-008', name: '艾司唑仑', spec: '1mg×20片', usage: '口服，睡前 1 片', taboo: '重症肌无力禁用', note: '长期使用可产生依赖性', stock: 42, unit: '盒' },
  { id: 'drug-009', name: '布洛芬缓释胶囊', spec: '300mg×24粒', usage: '口服，每日 2 次', taboo: '胃溃疡活动期禁用', note: '不宜长期服用', stock: 95, unit: '盒' },
  { id: 'drug-010', name: '倍他司汀', spec: '10mg×30片', usage: '口服，每日 3 次', taboo: '嗜铬细胞瘤禁用', note: '饭后服用可减轻胃部不适', stock: 8, unit: '盒' },
]

// ─── 知识库文档数据 ───
export const mockDocuments = [
  { id: 'doc-001', name: '缺血性脑卒中诊疗指南_2026.pdf', category: '临床指南', uploadedAt: '2026-06-10 09:00', chunkStatus: 'completed', vectorStatus: 'completed', enabled: true },
  { id: 'doc-002', name: '高血压防治指南.pdf', category: '临床指南', uploadedAt: '2026-06-09 14:30', chunkStatus: 'completed', vectorStatus: 'completed', enabled: true },
  { id: 'doc-003', name: '药品说明书-神经内科常用药.pdf', category: '药品说明', uploadedAt: '2026-06-08 11:00', chunkStatus: 'completed', vectorStatus: 'completed', enabled: true },
  { id: 'doc-004', name: '脑卒中康复治疗方案.docx', category: '康复方案', uploadedAt: '2026-06-07 16:20', chunkStatus: 'completed', vectorStatus: 'failed', enabled: false },
  { id: 'doc-005', name: '医学检验参考值手册.pdf', category: '参考手册', uploadedAt: '2026-06-06 08:45', chunkStatus: 'completed', vectorStatus: 'completed', enabled: true },
  { id: 'doc-006', name: 'AI 辅助诊疗系统说明文档.pdf', category: '系统文档', uploadedAt: '2026-06-05 13:10', chunkStatus: 'processing', vectorStatus: 'pending', enabled: true },
  { id: 'doc-007', name: '帕金森病诊疗规范_2026.pdf', category: '临床指南', uploadedAt: '2026-06-04 10:30', chunkStatus: 'pending', vectorStatus: 'pending', enabled: true },
  { id: 'doc-008', name: '常见药物相互作用表.xlsx', category: '药品说明', uploadedAt: '2026-06-03 15:00', chunkStatus: 'completed', vectorStatus: 'completed', enabled: true },
]

// ─── AI 调用日志 ───
export const mockAiLogs = [
  { id: 'log-001', module: '智能分诊', role: '患者', summary: '头痛伴呕吐，分诊至神经内科', status: 'success', duration: '1.2s', isMock: false, error: '-', time: '2026-06-16 09:15:23' },
  { id: 'log-002', module: 'AI 辅助诊断', role: '医生', summary: '分析头部 CT 影像，提示左侧基底节区高密度灶', status: 'success', duration: '3.8s', isMock: false, error: '-', time: '2026-06-16 09:20:45' },
  { id: 'log-003', module: '处方审核', role: '医生', summary: '审核处方：甘露醇+氨甲环酸，无相互作用', status: 'success', duration: '0.9s', isMock: false, error: '-', time: '2026-06-16 09:22:10' },
  { id: 'log-004', module: '智能病历生成', role: '医生', summary: '生成结构化学病历', status: 'success', duration: '2.1s', isMock: true, error: '-', time: '2026-06-16 08:30:00' },
  { id: 'log-005', module: '智能分诊', role: '患者', summary: '胸痛伴呼吸困难，分诊至心血管内科', status: 'failed', duration: '5.2s', isMock: false, error: 'API 超时，已降级至规则引擎', time: '2026-06-16 08:05:12' },
  { id: 'log-006', module: '处方审核', role: '医生', summary: '审核处方：阿替普酶 50mg，符合溶栓标准', status: 'success', duration: '1.5s', isMock: false, error: '-', time: '2026-06-16 07:55:33' },
  { id: 'log-007', module: '风险预警', role: '系统', summary: '患者王建国风险评估：高风险 (85%)', status: 'success', duration: '0.8s', isMock: false, error: '-', time: '2026-06-16 07:30:18' },
  { id: 'log-008', module: '智能分诊', role: '患者', summary: '右侧肢体麻木 3 天，分诊至神经内科', status: 'success', duration: '1.1s', isMock: true, error: '-', time: '2026-06-16 07:10:05' },
  { id: 'log-009', module: 'AI 辅助诊断', role: '医生', summary: '分析脑 MRI 影像，提示腔隙性脑梗死灶', status: 'failed', duration: '8.5s', isMock: false, error: '模型服务不可用 (503)', time: '2026-06-15 17:20:45' },
  { id: 'log-010', module: '风险预警', role: '系统', summary: '批量处方风险扫描：共扫描 45 份处方', status: 'success', duration: '4.2s', isMock: false, error: '-', time: '2026-06-15 16:00:00' },
  { id: 'log-011', module: '智能病历生成', role: '医生', summary: '生成出院小结', status: 'success', duration: '3.0s', isMock: false, error: '-', time: '2026-06-15 14:25:33' },
  { id: 'log-012', module: 'AI 辅助诊断', role: '医生', summary: '分析心电图，提示窦性心律 ST-T 改变', status: 'success', duration: '2.5s', isMock: true, error: '-', time: '2026-06-15 10:10:00' },
]

// ─── 检查项目数据 ───
export const mockExamItems = [
  { id: 1, name: '胸部 CT 平扫', departmentId: 'dept-006', departmentName: '影像科', category: 'CT', duration: 15, price: 280, status: 'active', createdAt: '2026-01-10' },
  { id: 2, name: '头颅 MRI 平扫', departmentId: 'dept-006', departmentName: '影像科', category: 'MRI', duration: 30, price: 560, status: 'active', createdAt: '2026-01-10' },
  { id: 3, name: '腹部超声', departmentId: 'dept-006', departmentName: '影像科', category: '超声', duration: 20, price: 180, status: 'active', createdAt: '2026-01-15' },
  { id: 4, name: '心脏彩超', departmentId: 'dept-006', departmentName: '影像科', category: '超声', duration: 30, price: 320, status: 'active', createdAt: '2026-02-01' },
  { id: 5, name: '颈椎 X 线正侧位', departmentId: 'dept-006', departmentName: '影像科', category: 'X 线', duration: 10, price: 120, status: 'inactive', createdAt: '2026-02-20' },
  { id: 6, name: '冠脉 CTA', departmentId: 'dept-006', departmentName: '影像科', category: 'CT', duration: 40, price: 980, status: 'active', createdAt: '2026-03-01' },
]

// ─── 检验项目数据 ───
export const mockLabItems = [
  { id: 1, name: '血常规', departmentId: 'dept-007', departmentName: '检验科', category: '血液学', sampleType: '全血', turnaroundTime: 60, price: 25, status: 'active', createdAt: '2026-01-10' },
  { id: 2, name: '肝功能全套', departmentId: 'dept-007', departmentName: '检验科', category: '生化', sampleType: '血清', turnaroundTime: 120, price: 120, status: 'active', createdAt: '2026-01-10' },
  { id: 3, name: '肾功能三项', departmentId: 'dept-007', departmentName: '检验科', category: '生化', sampleType: '血清', turnaroundTime: 120, price: 60, status: 'active', createdAt: '2026-01-15' },
  { id: 4, name: '甲状腺功能五项', departmentId: 'dept-007', departmentName: '检验科', category: '免疫', sampleType: '血清', turnaroundTime: 240, price: 200, status: 'active', createdAt: '2026-02-01' },
  { id: 5, name: '尿常规', departmentId: 'dept-007', departmentName: '检验科', category: '尿液学', sampleType: '尿液', turnaroundTime: 60, price: 15, status: 'active', createdAt: '2026-02-01' },
  { id: 6, name: '凝血四项', departmentId: 'dept-007', departmentName: '检验科', category: '血液学', sampleType: '血浆', turnaroundTime: 90, price: 80, status: 'inactive', createdAt: '2026-03-01' },
]

// ─── 通知模板数据 ───
export const mockNotificationTemplates = [
  { id: 1, name: '挂号成功通知', type: 'registration', channel: 'sms', title: '挂号成功', content: '您已成功挂号【{department}】{doctor}医生，就诊时间：{time}，请提前15分钟到达。', enabled: true, updatedAt: '2026-06-20 10:00' },
  { id: 2, name: '检查报告完成通知', type: 'exam_result', channel: 'sms', title: '检查报告已出', content: '您的{examName}检查报告已完成，请登录查看。', enabled: true, updatedAt: '2026-06-20 10:00' },
  { id: 3, name: '处方审核提醒', type: 'prescription_review', channel: 'app', title: '处方待审核', content: '您有一张新处方待审核，患者：{patientName}，请及时处理。', enabled: true, updatedAt: '2026-06-21 14:00' },
  { id: 4, name: 'AI 诊断完成通知', type: 'ai_diagnosis', channel: 'app', title: 'AI 辅助诊断完成', content: '患者{patientName}的AI辅助诊断已完成，请查看。', enabled: true, updatedAt: '2026-06-22 09:00' },
  { id: 5, name: '药品库存预警', type: 'inventory_warning', channel: 'app', title: '药品库存不足', content: '{drugName}当前库存仅剩{stock}，低于预警线，请及时补货。', enabled: false, updatedAt: '2026-06-23 16:00' },
]

// ─── 通知审计数据 ───
export const mockNotificationAudit = [
  { id: 1, templateId: 1, templateName: '挂号成功通知', recipient: '138****1234', channel: 'sms', status: 'sent', sentAt: '2026-06-25 08:30' },
  { id: 2, templateId: 1, templateName: '挂号成功通知', recipient: '139****5678', channel: 'sms', status: 'sent', sentAt: '2026-06-25 08:35' },
  { id: 3, templateId: 3, templateName: '处方审核提醒', recipient: 'doctor-001', channel: 'app', status: 'sent', sentAt: '2026-06-25 09:00' },
  { id: 4, templateId: 4, templateName: 'AI 诊断完成通知', recipient: 'doctor-002', channel: 'app', status: 'failed', sentAt: '2026-06-25 09:15', error: '推送服务超时' },
  { id: 5, templateId: 2, templateName: '检查报告完成通知', recipient: '137****9012', channel: 'sms', status: 'pending', sentAt: '2026-06-25 09:20' },
]

// ─── 设备分类数据 ───
export const mockDeviceCategories = [
  { categoryId: 1, categoryName: '影像设备', categoryCode: 'IMG', enabled: true, deviceCount: 8, remark: 'CT、MRI、超声等' },
  { categoryId: 2, categoryName: '检验设备', categoryCode: 'LAB', enabled: true, deviceCount: 5, remark: '生化分析仪、血细胞分析仪等' },
  { categoryId: 3, categoryName: '监护设备', categoryCode: 'MON', enabled: true, deviceCount: 4, remark: '心电监护仪、血压监护仪等' },
  { categoryId: 4, categoryName: '治疗设备', categoryCode: 'TREAT', enabled: false, deviceCount: 3, remark: '呼吸机、透析机等' },
]

// ─── 设备数据 ───
export const mockDevices = [
  { deviceId: 1, deviceCode: 'CT-001', deviceName: '西门子 SOMATOM CT', categoryId: 1, categoryName: '影像设备', departmentId: 6, departmentName: '影像科', manufacturer: '西门子医疗', model: 'SOMATOM go.Top', location: '门诊楼 3 层 CT 室', status: 'ENABLED', purchaseDate: '2024-06-01', lastMaintenanceAt: '2026-06-20T10:00:00', usageCount: 1280, maintenanceCount: 3, abnormalCount: 1, remark: '常规检查设备', createdAt: '2024-06-01', updatedAt: '2026-06-24' },
  { deviceId: 2, deviceCode: 'MRI-001', deviceName: 'GE Signa MRI', categoryId: 1, categoryName: '影像设备', departmentId: 6, departmentName: '影像科', manufacturer: 'GE 医疗', model: 'Signa Architect', location: '门诊楼 2 层 MRI 室', status: 'ENABLED', purchaseDate: '2024-08-15', lastMaintenanceAt: '2026-06-18T14:00:00', usageCount: 856, maintenanceCount: 2, abnormalCount: 0, remark: '', createdAt: '2024-08-15', updatedAt: '2026-06-24' },
  { deviceId: 3, deviceCode: 'US-001', deviceName: '飞利浦超声诊断仪', categoryId: 1, categoryName: '影像设备', departmentId: 6, departmentName: '影像科', manufacturer: '飞利浦医疗', model: 'EPIQ 7C', location: '门诊楼 3 层超声室', status: 'MAINTENANCE', purchaseDate: '2023-12-01', lastMaintenanceAt: '2026-06-24T09:00:00', usageCount: 2100, maintenanceCount: 5, abnormalCount: 2, remark: '探头需更换', createdAt: '2023-12-01', updatedAt: '2026-06-24' },
  { deviceId: 4, deviceCode: 'LAB-001', deviceName: '罗氏生化分析仪', categoryId: 2, categoryName: '检验设备', departmentId: 7, departmentName: '检验科', manufacturer: '罗氏诊断', model: 'Cobas 8000', location: '检验楼 2 层生化室', status: 'ENABLED', purchaseDate: '2025-03-01', lastMaintenanceAt: '2026-06-15T11:00:00', usageCount: 3200, maintenanceCount: 4, abnormalCount: 1, remark: '', createdAt: '2025-03-01', updatedAt: '2026-06-24' },
  { deviceId: 5, deviceCode: 'MON-001', deviceName: '迈瑞心电监护仪', categoryId: 3, categoryName: '监护设备', departmentId: 1, departmentName: '神经内科', manufacturer: '迈瑞医疗', model: 'iPM 9800', location: '住院楼 5 层护士站', status: 'ABNORMAL', purchaseDate: '2024-01-15', lastMaintenanceAt: '2026-06-10T15:00:00', usageCount: 560, maintenanceCount: 6, abnormalCount: 3, remark: '心电导联线接触不良', createdAt: '2024-01-15', updatedAt: '2026-06-23' },
]

// ─── 设备维保记录数据 ───
export const mockDeviceMaintenanceRecords = [
  { recordId: 1, deviceId: 1, deviceName: '西门子 SOMATOM CT', type: 'MAINTENANCE', description: '定期保养 - 球管检查、探测器校准', handler: '张工', cost: 5000, happenedAt: '2026-06-20', createdAt: '2026-06-20' },
  { recordId: 2, deviceId: 3, deviceName: '飞利浦超声诊断仪', type: 'REPAIR', description: '更换超声探头连接线缆', handler: '李工', cost: 3500, happenedAt: '2026-06-24', createdAt: '2026-06-24' },
  { recordId: 3, deviceId: 1, deviceName: '西门子 SOMATOM CT', type: 'INSPECTION', description: '年度计量检测', handler: '计量院', cost: 2000, happenedAt: '2026-06-01', createdAt: '2026-06-01' },
]

// ─── 设备使用记录数据 ───
export const mockDeviceUsageRecords = [
  { recordId: 1, deviceId: 1, deviceName: '西门子 SOMATOM CT', examOrderId: 1001, patientName: '王小明', doctorName: '张明远', usedAt: '2026-06-25 09:30', duration: 15 },
  { recordId: 2, deviceId: 1, deviceName: '西门子 SOMATOM CT', examOrderId: 1002, patientName: '李芳', doctorName: '李慧文', usedAt: '2026-06-25 10:00', duration: 20 },
  { recordId: 3, deviceId: 2, deviceName: 'GE Signa MRI', examOrderId: 1003, patientName: '赵强', doctorName: '张明远', usedAt: '2026-06-25 08:45', duration: 30 },
]

// ─── 设备统计数据 ───
export const mockDeviceStatistics = {
  totalDevices: 20,
  usageCount: 128,
  maintenanceCount: 12,
  abnormalCount: 3,
  usageRate: 0.76,
  categoryDistribution: [
    { categoryName: '影像设备', count: 8 },
    { categoryName: '检验设备', count: 5 },
    { categoryName: '监护设备', count: 4 },
    { categoryName: '治疗设备', count: 3 },
  ],
  monthlyUsageTrend: [
    { month: '2026-01', count: 980 },
    { month: '2026-02', count: 1050 },
    { month: '2026-03', count: 1120 },
    { month: '2026-04', count: 1080 },
    { month: '2026-05', count: 1200 },
    { month: '2026-06', count: 1280 },
  ],
}

// ─── RBAC 角色数据 ───
export const mockRbacRoles = [
  { roleId: 1, roleName: '超级管理员', roleCode: 'super_admin', description: '拥有系统全部权限', enabled: true, userCount: 1, createdAt: '2026-01-01' },
  { roleId: 2, roleName: '系统管理员', roleCode: 'sys_admin', description: '系统配置与用户管理权限', enabled: true, userCount: 2, createdAt: '2026-01-01' },
  { roleId: 3, roleName: '运营管理员', roleCode: 'ops_admin', description: '业务数据管理与统计查看权限', enabled: true, userCount: 3, createdAt: '2026-01-15' },
  { roleId: 4, roleName: '审计管理员', roleCode: 'audit_admin', description: '审计日志与监控查看权限', enabled: true, userCount: 1, createdAt: '2026-02-01' },
  { roleId: 5, roleName: '设备管理员', roleCode: 'device_admin', description: '设备管理相关权限', enabled: false, userCount: 0, createdAt: '2026-06-01' },
]

// ─── RBAC 菜单数据（树形）───
export const mockRbacMenus: RbacMenu[] = [
  { menuId: 1, parentId: null, menuName: '首页概览', path: '/', icon: 'home', sort: 1, enabled: true },
  { menuId: 2, parentId: null, menuName: '用户管理', path: '/users', icon: 'users', sort: 2, enabled: true },
  { menuId: 3, parentId: null, menuName: '医生管理', path: '/doctors', icon: 'doctor', sort: 3, enabled: true },
  { menuId: 4, parentId: null, menuName: '排班管理', path: '/schedules', icon: 'calendar', sort: 4, enabled: true },
  { menuId: 5, parentId: null, menuName: '设备管理', path: '/devices', icon: 'device', sort: 5, enabled: true,
    children: [
      { menuId: 51, parentId: 5, menuName: '设备分类', path: '/device-categories', icon: 'list', sort: 1, enabled: true },
      { menuId: 52, parentId: 5, menuName: '设备列表', path: '/devices', icon: 'table', sort: 2, enabled: true },
    ]
  },
  { menuId: 6, parentId: null, menuName: '系统配置', path: '/system-config', icon: 'settings', sort: 99, enabled: true },
  { menuId: 7, parentId: null, menuName: '权限管理', path: '/rbac/roles', icon: 'shield', sort: 98, enabled: true,
    children: [
      { menuId: 71, parentId: 7, menuName: '角色管理', path: '/rbac/roles', icon: 'role', sort: 1, enabled: true },
      { menuId: 72, parentId: 7, menuName: '菜单管理', path: '/rbac/menus', icon: 'menu', sort: 2, enabled: true },
      { menuId: 73, parentId: 7, menuName: '权限点管理', path: '/rbac/permissions', icon: 'key', sort: 3, enabled: true },
    ]
  },
]

// ─── RBAC 权限点数据 ───
export const mockRbacPermissions = [
  { permissionId: 1, permissionName: '查看首页', permissionCode: 'home:view', module: 'dashboard', method: 'GET', path: '/api/admin/**', enabled: true },
  { permissionId: 2, permissionName: '用户列表', permissionCode: 'users:list', module: 'users', method: 'GET', path: '/api/admin/users/**', enabled: true },
  { permissionId: 3, permissionName: '新增用户', permissionCode: 'users:create', module: 'users', method: 'POST', path: '/api/admin/patient/save', enabled: true },
  { permissionId: 4, permissionName: '用户状态', permissionCode: 'users:status', module: 'users', method: 'POST', path: '/api/admin/patient/status', enabled: true },
  { permissionId: 5, permissionName: '设备列表', permissionCode: 'devices:list', module: 'devices', method: 'GET', path: '/api/admin/devices', enabled: true },
  { permissionId: 6, permissionName: '新增设备', permissionCode: 'devices:create', module: 'devices', method: 'POST', path: '/api/admin/devices/save', enabled: true },
  { permissionId: 7, permissionName: '查看统计', permissionCode: 'statistics:view', module: 'statistics', method: 'GET', path: '/api/admin/statistics/**', enabled: true },
  { permissionId: 8, permissionName: '系统配置', permissionCode: 'config:manage', module: 'config', method: '*', path: '/api/admin/ai-config/**', enabled: true },
]

// ─── Dashboard 统计 ───
export const mockDashboardStats = {
  totalUsers: 2846,
  totalDoctors: 128,
  todayRegistrations: 67,
  aiCallCount: 1528,
  aiFailCount: 23,
  highRiskPrescriptions: 5,
  pendingItems: 12,
}

// ─── 统计数据 ───
export const mockStatisticsOverview: StatisticsOverview = {
  todayRegistrations: 156,
  todayConsultations: 132,
  todayPrescriptions: 98,
  todayExamOrders: 45,
  todayLabOrders: 67,
  activeDoctors: 48,
  availableBeds: 86,
  pendingReviews: 12,
  highRiskPrescriptions: 3,
}

export const mockDoctorRankings: DoctorRanking[] = [
  { doctorName: '张明远', departmentName: '神经内科', consultationCount: 32, completionRate: 0.97, prescriptionCount: 28 },
  { doctorName: '王建国', departmentName: '心血管内科', consultationCount: 28, completionRate: 0.95, prescriptionCount: 25 },
  { doctorName: '李慧文', departmentName: '神经内科', consultationCount: 24, completionRate: 0.92, prescriptionCount: 20 },
  { doctorName: '陈晓红', departmentName: '呼吸内科', consultationCount: 22, completionRate: 0.96, prescriptionCount: 18 },
  { doctorName: '赵丽华', departmentName: '内分泌科', consultationCount: 18, completionRate: 0.94, prescriptionCount: 15 },
]

export const mockDepartmentStats: DepartmentStats[] = [
  { departmentName: '神经内科', registrationCount: 42, consultationCount: 38, revenue: 16800 },
  { departmentName: '心血管内科', registrationCount: 36, consultationCount: 34, revenue: 15200 },
  { departmentName: '呼吸内科', registrationCount: 28, consultationCount: 26, revenue: 10400 },
  { departmentName: '消化内科', registrationCount: 24, consultationCount: 22, revenue: 8800 },
  { departmentName: '内分泌科', registrationCount: 20, consultationCount: 18, revenue: 7200 },
]

export const mockPharmacyStats: PharmacyStats = {
  dispenseCount: 70,
  returnCount: 4,
  inventoryWarningCount: 6,
  nearExpireBatchCount: 3,
  expiredBatchCount: 1,
}

// ─── 管理员账号数据 ───
export const mockAdminAccounts = [
  { id: 1, name: '张伟', account: 'zhangwei', role: '超级管理员', phone: '138****0001', email: 'zhangwei@cloudbrain.com', lastLoginAt: '2026-06-25 08:30', status: 'active', createdAt: '2026-01-15' },
  { id: 2, name: '李娜', account: 'lina', role: '系统管理员', phone: '138****0002', email: 'lina@cloudbrain.com', lastLoginAt: '2026-06-24 16:20', status: 'active', createdAt: '2026-01-15' },
  { id: 3, name: '王强', account: 'wangqiang', role: '运营管理员', phone: '138****0003', email: 'wangqiang@cloudbrain.com', lastLoginAt: '2026-06-25 09:10', status: 'active', createdAt: '2026-02-20' },
  { id: 4, name: '赵敏', account: 'zhaomin', role: '运营管理员', phone: '138****0004', email: 'zhaomin@cloudbrain.com', lastLoginAt: '2026-06-20 11:00', status: 'inactive', createdAt: '2026-03-10' },
  { id: 5, name: '陈波', account: 'chenbo', role: '审计管理员', phone: '138****0005', email: 'chenbo@cloudbrain.com', lastLoginAt: '2026-06-23 14:30', status: 'active', createdAt: '2026-03-15' },
  { id: 6, name: '刘芳', account: 'liufang', role: '系统管理员', phone: '138****0006', email: 'liufang@cloudbrain.com', lastLoginAt: '2026-06-25 07:50', status: 'active', createdAt: '2026-04-01' },
]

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
