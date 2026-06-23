/**
 * Mock 请求处理器注册表
 * 以 `METHOD /path` 为 key, 匹配 apiRequest 的请求并返回 Mock 数据
 *
 * 维护规则：
 * - 所有新 API 端点必须在此注册 mock handler（VITE_USE_MOCK=true 时生效）
 * - 同时维护旧路径和新路径的 handler，保证视图层向后兼容
 * - 所有响应格式严格对齐 前端worker交接文档.md 中的定义
 */
import { mockAnalysis, triageSteps, mockDoctors, allDepts } from '@/mock/triage'
import { deptCategories, mockDoctorList } from '@/mock/appointment'

type MockHandler = (params?: any) => any

function delay(ms: number) {
  return new Promise(r => setTimeout(r, ms))
}

// ====== 患者端 Mock 数据 ======

// 当前登录患者上下文
const currentMockPatient = {
  id: 1,
  username: 'patient001',
  name: '王小明',
  gender: '男',
  age: 22,
  phone: '138****5678',
  allergyHistory: '青霉素过敏',
  pastHistory: '无重大既往史',
  currentMedication: '无',
}

// 示例科室（增强版）
const mockDepartments = [
  { id: 1, name: '呼吸内科', description: '呼吸系统相关疾病诊疗', enabled: true },
  { id: 2, name: '消化内科', description: '消化系统相关疾病诊疗', enabled: true },
  { id: 3, name: '心血管内科', description: '心血管系统相关疾病诊疗', enabled: true },
  { id: 4, name: '神经内科', description: '神经系统相关疾病诊疗', enabled: true },
  { id: 5, name: '儿科', description: '儿童常见疾病诊疗', enabled: true },
]

// 示例医生（增强版，对齐 handoff 格式）
const mockDoctorsEnhanced = [
  { doctorId: 1, name: '张医生', departmentId: 1, departmentName: '呼吸内科', title: '副主任医师', specialty: '呼吸系统疾病', available: true, queueCount: 3, estimatedWaitMinutes: 30, timeSlots: ['09:30', '10:00'] },
  { doctorId: 2, name: '李敏', departmentId: 1, departmentName: '呼吸内科', title: '主任医师', specialty: '肺部疾病、支气管镜', available: true, queueCount: 5, estimatedWaitMinutes: 45, timeSlots: ['09:00', '10:30'] },
  { doctorId: 3, name: '赵强', departmentId: 3, departmentName: '心血管内科', title: '主治医师', specialty: '高血压、冠心病', available: true, queueCount: 2, estimatedWaitMinutes: 15, timeSlots: ['09:30', '14:00'] },
]

// 示例挂号记录
const mockRegistrationRecords = [
  {
    registrationId: 1,
    registrationNo: 'REG202606230001D01',
    patientId: 1,
    patientName: '王小明',
    doctorId: 1,
    doctorName: '张医生',
    departmentName: '呼吸内科',
    queueNo: 'A001',
    status: 'PENDING',
    statusText: '待就诊',
    visitDate: '2026-06-23',
    visitTime: '09:30',
  },
  {
    registrationId: 2,
    registrationNo: 'REG202606220001D01',
    patientId: 1,
    patientName: '王小明',
    doctorId: 2,
    doctorName: '李敏',
    departmentName: '呼吸内科',
    queueNo: 'A003',
    status: 'COMPLETED',
    statusText: '已完成',
    visitDate: '2026-06-22',
    visitTime: '10:00',
  },
]

// 示例病历列表
const mockMedicalRecords = [
  {
    recordId: 1,
    registrationId: 1,
    chiefComplaint: '胸闷气短',
    diagnosis: '胸闷待查',
    doctorName: '张明远',
    departmentName: '神经内科',
    visitTime: '2026-06-23 10:00',
    aiGenerated: true,
    doctorConfirmed: true,
  },
]

// 示例病历详情
const mockMedicalRecordDetail = {
  recordId: 1,
  registrationId: 1,
  chiefComplaint: '胸闷气短',
  presentIllness: '活动后胸闷，休息后缓解',
  pastHistory: '无重大既往史',
  physicalExam: '生命体征平稳',
  diagnosis: '胸闷待查',
  treatmentAdvice: '建议完善检查并随访',
  doctorName: '张明远',
  departmentName: '神经内科',
  aiGenerated: true,
  doctorConfirmed: true,
}

// 示例处方列表
const mockPrescriptions = [
  {
    prescriptionId: 1,
    prescriptionNo: 'RX202606230001',
    registrationId: 1,
    diagnosis: '胸闷待查',
    status: 'PENDING_DISPENSE',
    statusText: '待发药',
    doctorName: '张明远',
    createdAt: '2026-06-23 10:20',
    items: [
      { drugName: '阿司匹林肠溶片', specification: '100mg*30片', dosage: '100mg', frequency: '每日 1 次', usageMethod: '口服', quantity: '1' },
    ],
  },
]

// 示例检查结果列表
const mockExamResults = [
  {
    resultId: 1,
    type: 'EXAM',
    itemName: '胸部 CT',
    resultSummary: '胸部 CT 未见明显异常',
    abnormalFlags: '未见明显异常',
    doctorInterpretation: '建议结合临床症状随访',
    aiInterpretation: 'AI 辅助解释内容',
    createdAt: '2026-06-23 11:00',
  },
]

// 示例检验结果列表
const mockLabResults = [
  {
    resultId: 1,
    type: 'LAB',
    itemName: '血常规',
    resultSummary: '白细胞轻度升高',
    abnormalFlags: '白细胞偏高',
    doctorInterpretation: '提示可能存在感染或炎症反应',
    aiInterpretation: 'AI 辅助解释内容',
    createdAt: '2026-06-23 11:30',
  },
]

// 示例健康建议
const mockHealthAdvice = {
  dietAdvice: '清淡饮食，避免高盐高脂。',
  exerciseAdvice: '症状稳定后进行低强度有氧运动。',
  lifestyleAdvice: '规律作息，避免熬夜。',
  followUpReminder: '胸闷加重时及时复诊。',
  modelUsed: false,
  mockUsed: true,
}

// ====== Handler 注册表 ======

const handlers: Record<string, MockHandler> = {

  // ── Auth / 认证 ──

  'POST /api/auth/captcha/send': async (body: any) => {
    await delay(500)
    return {
      data: {
        captchaToken: 'CAPTCHA-mock-' + Date.now(),
        expiresInSeconds: 300,
        mockCode: '123456',
      },
    }
  },

  'POST /api/auth/captcha/verify': async (body: any) => {
    await delay(300)
    return { data: { verified: true } }
  },

  'POST /api/patient/register': async (body: any) => {
    await delay(800)
    return {
      data: {
        patientId: Date.now(),
        username: body.username || '',
        name: body.name || '',
        enabled: true,
      },
    }
  },

  'POST /api/patient/login': async (body: any) => {
    await delay(800)
    return {
      data: {
        token: 'mock-token-patient-' + Date.now(),
        patient: {
          ...currentMockPatient,
          phone: body?.phone || '138****5678',
        },
      },
    }
  },

  'GET /api/patient/remember-password': async () => {
    await delay(200)
    return { data: { remembered: false } }
  },

  // ── Patient Info / 患者资料 ──

  'GET /api/patient/info': async () => {
    await delay(300)
    return { data: { ...currentMockPatient } }
  },

  'PUT /api/patient/info': async (body: any) => {
    await delay(400)
    return {
      data: {
        id: 1,
        name: body.name || currentMockPatient.name,
        phone: body.phone || currentMockPatient.phone,
        allergyHistory: body.allergyHistory || currentMockPatient.allergyHistory,
        pastHistory: body.pastHistory || currentMockPatient.pastHistory,
        currentMedication: body.currentMedication || currentMockPatient.currentMedication,
      },
    }
  },

  // ── Home / 首页 ──

  'GET /api/patient/home/summary': async () => {
    await delay(500)
    return {
      data: {
        patientName: '王小明',
        pendingRegistrationCount: 1,
        latestRegistration: {
          registrationId: 1,
          departmentName: '呼吸内科',
          doctorName: '张医生',
          queueNo: 'A001',
          status: 'PENDING',
          statusText: '待就诊',
        },
        latestMedicalRecord: {
          recordId: 1,
          diagnosis: '胸闷待查',
          visitTime: '2026-06-23 10:00',
        },
        latestPrescription: {
          prescriptionId: 1,
          prescriptionNo: 'RX202606230001',
          status: 'PENDING_DISPENSE',
        },
      },
    }
  },

  'GET /api/patient/health-trend': async () => {
    await delay(300)
    return {
      data: [
        { date: '2026-06-23', metricName: '血压', metricValue: '120/80', unit: 'mmHg', status: 'NORMAL' },
        { date: '2026-06-22', metricName: '体温', metricValue: '36.5', unit: '℃', status: 'NORMAL' },
      ],
    }
  },

  // ── Triage / 智能分诊（旧路径 — 向后兼容） ──

  'POST /api/triage/submit': async () => {
    await delay(1000)
    return { data: { analysis: mockAnalysis, dept: '呼吸内科' } }
  },

  'GET /api/triage/result': async () => {
    await delay(800)
    return {
      data: {
        recommendedDepartment: { name: '呼吸内科' },
        reason: '根据您描述的症状，建议就诊呼吸内科。',
        riskLevel: 'low',
        suggestions: mockAnalysis,
        mockUsed: true,
      },
    }
  },

  // ── Triage / 智能分诊（新路径，对齐 handoff 文档） ──

  'POST /api/ai/consult/chat': async (body: any) => {
    await delay(800)
    return {
      data: {
        reply: '建议优先选择呼吸内科或心内科进一步评估。',
        draftTriageId: 1,
        recommendedDepartment: '呼吸内科',
        recommendedDoctor: '张医生',
        riskLevel: '中风险',
        evidence: '命中胸闷、气短关键词',
        modelUsed: false,
        mockUsed: true,
        ragHit: true,
      },
    }
  },

  'POST /api/ai/consult/chat/stream': async (body: any) => {
    await delay(300)
    // 流式接口的响应由 SSE 客户端处理，这里只做占位
    return {
      data: {
        reply: '建议优先选择呼吸内科进一步评估。',
        draftTriageId: 1,
        recommendedDepartment: '呼吸内科',
        recommendedDoctor: '张医生',
        riskLevel: '中风险',
        modelUsed: false,
        mockUsed: true,
      },
    }
  },

  'POST /api/triage/consult': async (body: any) => {
    await delay(600)
    return {
      data: {
        triageId: 1,
        patientId: 1,
        departmentName: '呼吸内科',
        doctorName: '张医生',
        riskLevel: '中风险',
        chiefComplaint: '胸闷气短 2 天',
        confirmed: true,
      },
    }
  },

  'GET /api/triage/result/*': async () => {
    await delay(500)
    return {
      data: {
        triageId: 1,
        chiefComplaint: '胸闷气短 2 天',
        recommendedDepartment: '呼吸内科',
        recommendedDoctor: '张医生',
        riskLevel: '中风险',
        basis: '胸闷、气短、心悸',
        attention: '如胸痛加重或呼吸困难，请及时急诊。',
      },
    }
  },

  // ── Triage Steps（本地步骤） ──

  'GET /api/triage/steps': async () => {
    await delay(200)
    return { data: triageSteps }
  },

  'GET /api/depts': async () => {
    await delay(200)
    return { data: allDepts }
  },

  // ── Department / 科室（旧路径 — 向后兼容） ──

  'GET /api/departments/categories': async () => {
    await delay(300)
    return { data: deptCategories }
  },

  'GET /api/doctors': async (params?: any) => {
    await delay(300)
    if (params?.dept) return { data: mockDoctorList.filter((d: any) => d.dept === params.dept) }
    return { data: mockDoctorList }
  },

  // ── Department / 科室（新路径，对齐 handoff 文档） ──

  'GET /api/department/list': async () => {
    await delay(300)
    return { data: mockDepartments }
  },

  'GET /api/doctor/list': async (params?: any) => {
    await delay(300)
    const departmentId = params?.departmentId
    if (departmentId) {
      return { data: mockDoctorsEnhanced.filter(d => d.departmentId === Number(departmentId)) }
    }
    return { data: mockDoctorsEnhanced }
  },

  // ── Registration / 挂号（旧路径 — 向后兼容） ──

  'POST /api/registration': async (body: any) => {
    await delay(800)
    return { data: { id: 'apt-' + Date.now(), status: 'confirmed', ...body } }
  },

  // ── Registration / 挂号（新路径，对齐 handoff 文档） ──

  'GET /api/registration/queue-estimate': async (params?: any) => {
    await delay(200)
    return {
      data: {
        doctorId: params?.doctorId || 1,
        queueCount: 3,
        estimatedWaitMinutes: 30,
        available: true,
      },
    }
  },

  'POST /api/registration/create': async (body: any) => {
    await delay(800)
    return {
      data: {
        registrationId: Date.now(),
        registrationNo: 'REG' + new Date().toISOString().slice(0, 10).replace(/-/g, '') + '001D01',
        patientId: 1,
        patientName: '王小明',
        doctorId: body.doctorId || 1,
        doctorName: '张医生',
        departmentName: '呼吸内科',
        queueNo: 'A001',
        status: 'PENDING',
        statusText: '待就诊',
        visitDate: body.visitDate || '2026-06-23',
        visitTime: body.visitTime || '09:30',
      },
    }
  },

  'GET /api/registration/list': async () => {
    await delay(300)
    return { data: mockRegistrationRecords }
  },

  'GET /api/registration/detail/*': async () => {
    await delay(300)
    return {
      data: {
        registrationId: 1,
        registrationNo: 'REG202606230001D01',
        departmentName: '呼吸内科',
        doctorName: '张医生',
        queueNo: 'A001',
        status: 'PENDING',
        statusText: '待就诊',
        visitDate: '2026-06-23',
        visitTime: '09:30',
        clinicRoom: '门诊楼 3 层 301 诊室',
      },
    }
  },

  'POST /api/registration/cancel': async (body: any) => {
    await delay(400)
    return {
      data: {
        registrationId: body.registrationId || 1,
        status: 'CANCELLED',
        statusText: '已取消',
      },
    }
  },

  // ── Medical Record / 病历 ──

  'GET /api/medical-record/list': async () => {
    await delay(300)
    return { data: mockMedicalRecords }
  },

  'GET /api/medical-record/detail/*': async () => {
    await delay(300)
    return { data: { ...mockMedicalRecordDetail } }
  },

  // ── Prescription / 处方 ──

  'GET /api/prescription/list': async () => {
    await delay(300)
    return { data: mockPrescriptions }
  },

  'GET /api/prescription/detail/*': async () => {
    await delay(300)
    return {
      data: {
        prescriptionId: 1,
        prescriptionNo: 'RX202606230001',
        diagnosis: '胸闷待查',
        status: 'PENDING_DISPENSE',
        statusText: '待发药',
        items: [
          { drugName: '阿司匹林肠溶片', specification: '100mg*30片', dosage: '100mg', frequency: '每日 1 次', usageMethod: '口服', quantity: '1' },
        ],
      },
    }
  },

  // ── Exam Result / 检查结果 ──

  'GET /api/exam-result/list': async () => {
    await delay(300)
    return { data: mockExamResults }
  },

  'GET /api/exam-result/detail/*': async () => {
    await delay(200)
    return {
      data: {
        resultId: 1,
        examNo: 'EXR202606230001',
        itemName: '胸部 CT',
        resultSummary: '胸部 CT 未见明显异常',
        abnormalFlags: '未见明显异常',
        doctorInterpretation: '建议结合临床症状随访',
        aiInterpretation: 'AI 辅助解释内容',
        createdAt: '2026-06-23 11:00',
      },
    }
  },

  // ── Lab Result / 检验结果 ──

  'GET /api/lab-result/list': async () => {
    await delay(300)
    return { data: mockLabResults }
  },

  'GET /api/lab-result/detail/*': async () => {
    await delay(200)
    return {
      data: {
        resultId: 1,
        labNo: 'LAB202606230001',
        itemName: '血常规',
        sampleType: '静脉血',
        resultSummary: '白细胞轻度升高',
        abnormalFlags: '白细胞偏高',
        doctorInterpretation: '提示可能存在感染或炎症反应',
        aiInterpretation: 'AI 辅助解释内容',
        createdAt: '2026-06-23 11:30',
      },
    }
  },

  // ── Health Advice / 健康建议（旧路径 — 向后兼容） ──

  'POST /api/health-advice/generate': async () => {
    await delay(1500)
    return { data: { advice: '建议保持规律作息，适当运动，均衡饮食。', createdAt: new Date().toISOString() } }
  },

  // ── Health Advice / 健康建议（新路径，对齐 handoff 文档） ──

  'GET /api/health-advice/latest': async () => {
    await delay(300)
    return { data: { ...mockHealthAdvice } }
  },

  'POST /api/ai/health-advice/generate': async () => {
    await delay(1200)
    return { data: { ...mockHealthAdvice } }
  },

  'POST /api/ai/health-advice/generate/stream': async () => {
    await delay(300)
    return { data: { ...mockHealthAdvice } }
  },

  // ── Notification / 通知（对齐 handoff 文档格式） ──

  'GET /api/notifications': async () => {
    await delay(200)
    return {
      data: {
        unreadCount: 1,
        items: [
          {
            id: 1,
            eventId: 'NOTIFY-mock-001',
            messageType: 'EXAM_RESULT_COMPLETED',
            title: '检查结果已完成',
            content: '胸部 CT 结果已完成',
            read: false,
            deliveryStatus: 'DELIVERED',
            createdAt: '2026-06-23 12:00',
          },
        ],
      },
    }
  },

  'POST /api/notifications/*': async () => {
    await delay(200)
    return {
      data: {
        id: 1,
        read: true,
        unreadCount: 0,
      },
    }
  },
}

export function getMockHandler(method: string, path: string): MockHandler | undefined {
  const cleanPath = path.split('?')[0] // 去掉 query 参数
  const key = `${method} ${cleanPath}`
  // 精确匹配
  if (handlers[key]) return handlers[key]
  // 前缀匹配（支持动态路径如 /notifications/:id/read）
  for (const [hk, h] of Object.entries(handlers)) {
    const [hm, hp] = hk.split(' ')
    if (hm !== method) continue
    // 如果 handler key 以 * 结尾，匹配前缀
    if (hp.endsWith('/*') && cleanPath.startsWith(hp.slice(0, -1))) return h
  }
  return undefined
}
