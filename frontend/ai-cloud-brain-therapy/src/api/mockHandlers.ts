/**
 * Mock 请求处理器注册表
 * 以 `METHOD /path` 为 key, 匹配 apiRequest 的请求并返回 Mock 数据
 * 严格对齐 docs/api/patient-api.md 定义的接口
 */
import type {
  CaptchaSendResponse,
  LoginResponse,
  HomeSummary,
  HealthTrendItem,
  ConsultChatResponse,
  TriageConsultResponse,
  TriageResult,
  Department,
  Doctor,
  QueueEstimate,
  RegistrationInfo,
  RegistrationDetail,
  CancelRegistrationResponse,
  MedicalRecordSummary,
  MedicalRecordDetail,
  PrescriptionSummary,
  PrescriptionDetail,
  ExamResultSummary,
  ExamResultDetail,
  LabResultSummary,
  LabResultDetail,
  HealthAdvice,
  NotificationListResponse,
  MarkNotificationReadResponse,
  PatientInfo,
} from '@/types'

type MockHandler = (params?: any) => any

function delay(ms: number) {
  return new Promise(r => setTimeout(r, ms))
}

// ===== 调试日志 =====

let logCounter = 0
const LOG_STYLE = 'color:#6abf69;font-weight:bold'
const LOG_STYLE_REQ = 'color:#8ab4f8'
const LOG_STYLE_RESP = 'color:#a8d8a8'
const LOG_STYLE_ERR = 'color:#f28b82'

function formatForLog(value: any): string {
  try { return JSON.stringify(value, null, 2) }
  catch { return String(value) }
}

function logMockRequest(method: string, path: string, params?: any) {
  logCounter++
  const id = String(logCounter).padStart(3, '0')
  console.group(`%c[Mock] #${id} ${method} ${path}`, LOG_STYLE)
  if (params !== undefined) {
    console.log('%cRequest:', LOG_STYLE_REQ, params)
  }
}

function logMockResponse(data: any) {
  console.log('%cResponse:', LOG_STYLE_RESP, data)
  console.groupEnd()
}

function logMockError(err: unknown) {
  console.log('%cError:', LOG_STYLE_ERR, err)
  console.groupEnd()
}

const handlers: Record<string, MockHandler> = {

  // ===== 验证码 =====

  'POST /api/auth/captcha/send': async (body?: { phone: string }): Promise<{ data: CaptchaSendResponse }> => {
    await delay(500)
    return {
      data: {
        captchaToken: 'CAPTCHA-' + Date.now().toString(36).toUpperCase(),
        expiresInSeconds: 300,
        mockCode: '123456',
      },
    }
  },

  'POST /api/auth/captcha/verify': async (body?: { captchaToken: string; code: string }): Promise<{ data: { verified: boolean } }> => {
    await delay(300)
    return { data: { verified: true } }
  },

  // ===== 患者注册 =====

  'POST /api/patient/register': async (body?: any): Promise<{ data: any }> => {
    await delay(600)
    return {
      data: {
        patientId: 1,
        username: body?.username || 'patient001',
        name: body?.name || '王小明',
        enabled: true,
      },
    }
  },

  // ===== 患者登录 =====

  'POST /api/patient/login': async (body?: any): Promise<{ data: LoginResponse }> => {
    await delay(800)
    return {
      data: {
        token: 'patient-jwt-mock-' + Date.now(),
        patient: {
          id: 1,
          username: body?.username || 'patient001',
          name: '王小明',
          gender: '男',
          age: 22,
          phone: '138****5678',
          allergyHistory: '青霉素过敏',
          pastHistory: '无重大既往史',
          currentMedication: '无',
        },
      },
    }
  },

  // ===== 患者资料 =====

  'GET /api/patient/info': async (): Promise<{ data: PatientInfo }> => {
    await delay(300)
    return {
      data: {
        id: 1,
        username: 'patient001',
        name: '王小明',
        gender: '男',
        age: 22,
        phone: '138****5678',
        allergyHistory: '青霉素过敏',
        pastHistory: '无重大既往史',
        currentMedication: '无',
      },
    }
  },

  'PUT /api/patient/info': async (body?: any): Promise<{ data: any }> => {
    await delay(400)
    return {
      data: {
        id: 1,
        name: body?.name || '王小明',
        phone: body?.phone || '13800000000',
        allergyHistory: body?.allergyHistory || '青霉素过敏',
        pastHistory: body?.pastHistory || '无重大既往史',
        currentMedication: body?.currentMedication || '无',
      },
    }
  },

  // ===== 首页 =====

  'GET /api/patient/home/summary': async (): Promise<{ data: HomeSummary }> => {
    await delay(400)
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

  // ===== 健康趋势 =====

  'GET /api/patient/health-trend': async (): Promise<{ data: HealthTrendItem[] }> => {
    await delay(300)
    return {
      data: [
        { date: '2026-06-23', metricName: '血压', metricValue: '120/80', unit: 'mmHg', status: 'NORMAL' },
        { date: '2026-06-22', metricName: '心率', metricValue: '72', unit: 'bpm', status: 'NORMAL' },
        { date: '2026-06-21', metricName: '体温', metricValue: '36.5', unit: '℃', status: 'NORMAL' },
      ],
    }
  },

  // ===== AI 分诊 =====

  'POST /api/ai/consult/chat': async (body?: { sessionId: string; message: string; answers?: any[] }): Promise<{ data: ConsultChatResponse }> => {
    await delay(1000)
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

  'POST /api/triage/consult': async (body?: { draftTriageId: number }): Promise<{ data: TriageConsultResponse }> => {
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

  'GET /api/triage/result/*': async (): Promise<{ data: TriageResult }> => {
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

  // ===== 科室与医生 =====

  'GET /api/department/list': async (): Promise<{ data: Department[] }> => {
    await delay(300)
    return {
      data: [
        { id: 1, name: '呼吸内科', description: '呼吸系统相关疾病诊疗', enabled: true },
        { id: 2, name: '心内科', description: '心血管系统疾病诊疗', enabled: true },
        { id: 3, name: '消化内科', description: '消化系统相关疾病诊疗', enabled: true },
        { id: 4, name: '神经内科', description: '神经系统相关疾病诊疗', enabled: true },
        { id: 5, name: '骨科', description: '骨骼与关节相关疾病诊疗', enabled: true },
        { id: 6, name: '儿科', description: '儿童相关疾病诊疗', enabled: true },
      ],
    }
  },

  'GET /api/doctor/list': async (params?: { departmentId?: number }): Promise<{ data: Doctor[] }> => {
    await delay(300)
    const allDoctors: Doctor[] = [
      { doctorId: 1, name: '张医生', departmentId: 1, departmentName: '呼吸内科', title: '副主任医师', specialty: '呼吸系统疾病', available: true, queueCount: 3, estimatedWaitMinutes: 30, timeSlots: ['09:30', '10:00', '10:30'] },
      { doctorId: 2, name: '李医生', departmentId: 1, departmentName: '呼吸内科', title: '主治医师', specialty: '慢性阻塞性肺疾病', available: true, queueCount: 5, estimatedWaitMinutes: 45, timeSlots: ['09:00', '09:30'] },
      { doctorId: 3, name: '王医生', departmentId: 2, departmentName: '心内科', title: '主任医师', specialty: '冠心病、高血压', available: true, queueCount: 2, estimatedWaitMinutes: 20, timeSlots: ['10:00', '10:30', '14:00'] },
      { doctorId: 4, name: '赵医生', departmentId: 3, departmentName: '消化内科', title: '副主任医师', specialty: '胃肠疾病', available: true, queueCount: 0, estimatedWaitMinutes: 0, timeSlots: ['09:00', '14:30'] },
    ]
    if (params?.departmentId) {
      return { data: allDoctors.filter(d => d.departmentId === Number(params.departmentId)) }
    }
    return { data: allDoctors }
  },

  // ===== 挂号 =====

  'GET /api/registration/queue-estimate': async (params?: { doctorId?: number; visitDate?: string; timeSlot?: string }): Promise<{ data: QueueEstimate }> => {
    await delay(300)
    return {
      data: {
        doctorId: Number(params?.doctorId) || 1,
        queueCount: 3,
        estimatedWaitMinutes: 30,
        available: true,
      },
    }
  },

  'POST /api/registration/create': async (body?: any): Promise<{ data: RegistrationInfo }> => {
    await delay(600)
    return {
      data: {
        registrationId: Date.now(),
        registrationNo: 'REG' + new Date().toISOString().slice(0,10).replace(/-/g,'') + '001D01',
        patientId: 1,
        patientName: '王小明',
        doctorId: body?.doctorId || 1,
        doctorName: body?.doctorName || '张医生',
        departmentName: body?.departmentName || '呼吸内科',
        queueNo: 'A001',
        status: 'PENDING',
        statusText: '待就诊',
        visitDate: body?.visitDate || '2026-06-23',
        visitTime: body?.visitTime || '09:30',
      },
    }
  },

  'GET /api/registration/detail/*': async (): Promise<{ data: RegistrationDetail }> => {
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

  'GET /api/registration/list': async (): Promise<{ data: RegistrationInfo[] }> => {
    await delay(300)
    return {
      data: [
        { registrationId: 1, registrationNo: 'REG202606230001D01', departmentName: '呼吸内科', doctorName: '张医生', queueNo: 'A001', status: 'PENDING', statusText: '待就诊', visitDate: '2026-06-23', visitTime: '09:30', patientId: 1, patientName: '王小明', doctorId: 1 },
        { registrationId: 2, registrationNo: 'REG202606200002D01', departmentName: '心内科', doctorName: '王医生', queueNo: 'B002', status: 'COMPLETED', statusText: '已完成', visitDate: '2026-06-20', visitTime: '10:00', patientId: 1, patientName: '王小明', doctorId: 3 },
      ],
    }
  },

  'POST /api/registration/cancel': async (body?: { registrationId: number }): Promise<{ data: CancelRegistrationResponse }> => {
    await delay(400)
    return {
      data: {
        registrationId: body?.registrationId || 1,
        status: 'CANCELLED',
        statusText: '已取消',
      },
    }
  },

  // ===== 病历 =====

  'GET /api/medical-record/list': async (): Promise<{ data: MedicalRecordSummary[] }> => {
    await delay(300)
    return {
      data: [
        { recordId: 1, registrationId: 1, chiefComplaint: '胸闷气短', diagnosis: '胸闷待查', doctorName: '张明远', departmentName: '呼吸内科', visitTime: '2026-06-23 10:00', aiGenerated: true, doctorConfirmed: true },
      ],
    }
  },

  'GET /api/medical-record/detail/*': async (): Promise<{ data: MedicalRecordDetail }> => {
    await delay(300)
    return {
      data: {
        recordId: 1,
        registrationId: 1,
        chiefComplaint: '胸闷气短',
        presentIllness: '活动后胸闷，休息后缓解',
        pastHistory: '无重大既往史',
        physicalExam: '生命体征平稳',
        diagnosis: '胸闷待查',
        treatmentAdvice: '建议完善检查并随访',
        doctorName: '张明远',
        departmentName: '呼吸内科',
        aiGenerated: true,
        doctorConfirmed: true,
      },
    }
  },

  // ===== 处方 =====

  'GET /api/prescription/list': async (): Promise<{ data: PrescriptionSummary[] }> => {
    await delay(300)
    return {
      data: [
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
      ],
    }
  },

  'GET /api/prescription/detail/*': async (): Promise<{ data: PrescriptionDetail }> => {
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
          { drugName: '氨溴索片', specification: '30mg*20片', dosage: '30mg', frequency: '每日 3 次', usageMethod: '饭后服用', quantity: '1' },
        ],
      },
    }
  },

  // ===== 检查结果 =====

  'GET /api/exam-result/list': async (): Promise<{ data: ExamResultSummary[] }> => {
    await delay(300)
    return {
      data: [
        { resultId: 1, type: 'EXAM', itemName: '胸部 CT', resultSummary: '胸部 CT 未见明显异常', abnormalFlags: '未见明显异常', doctorInterpretation: '建议结合临床症状随访', aiInterpretation: 'AI 辅助解释内容', createdAt: '2026-06-23 11:00' },
      ],
    }
  },

  'GET /api/exam-result/detail/*': async (): Promise<{ data: ExamResultDetail }> => {
    await delay(300)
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

  // ===== 检验结果 =====

  'GET /api/lab-result/list': async (): Promise<{ data: LabResultSummary[] }> => {
    await delay(300)
    return {
      data: [
        { resultId: 1, type: 'LAB', itemName: '血常规', resultSummary: '白细胞轻度升高', abnormalFlags: '白细胞偏高', doctorInterpretation: '提示可能存在感染或炎症反应', aiInterpretation: 'AI 辅助解释内容', createdAt: '2026-06-23 11:30' },
      ],
    }
  },

  'GET /api/lab-result/detail/*': async (): Promise<{ data: LabResultDetail }> => {
    await delay(300)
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

  // ===== 健康建议 =====

  'GET /api/health-advice/latest': async (): Promise<{ data: HealthAdvice }> => {
    await delay(300)
    return {
      data: {
        dietAdvice: '清淡饮食，避免高盐高脂。',
        exerciseAdvice: '症状稳定后进行低强度有氧运动。',
        lifestyleAdvice: '规律作息，避免熬夜。',
        followUpReminder: '胸闷加重时及时复诊。',
        modelUsed: false,
        mockUsed: true,
      },
    }
  },

  'POST /api/ai/health-advice/generate': async (body?: { focus?: string }): Promise<{ data: HealthAdvice }> => {
    await delay(1200)
    return {
      data: {
        dietAdvice: '建议多摄入富含维生素C的食物，如橙子、猕猴桃。',
        exerciseAdvice: '每日散步 30 分钟，避免剧烈运动。',
        lifestyleAdvice: '保持规律作息，每晚 23:00 前入睡。',
        followUpReminder: '症状持续请及时复诊。',
        modelUsed: false,
        mockUsed: true,
      },
    }
  },

  // ===== 通知 =====

  'GET /api/notifications': async (): Promise<{ data: NotificationListResponse }> => {
    await delay(200)
    return {
      data: {
        unreadCount: 2,
        items: [
          { id: 1, eventId: 'NOTIFY-001', messageType: 'EXAM_RESULT_COMPLETED', title: '检查结果已完成', content: '胸部 CT 结果已完成', read: false, deliveryStatus: 'DELIVERED', createdAt: '2026-06-23 12:00' },
          { id: 2, eventId: 'NOTIFY-002', messageType: 'REGISTRATION_REMINDER', title: '就诊提醒', content: '您明天 09:30 在呼吸内科就诊', read: false, deliveryStatus: 'DELIVERED', createdAt: '2026-06-22 10:00' },
        ],
      },
    }
  },

  'POST /api/notifications/*/read': async (): Promise<{ data: MarkNotificationReadResponse }> => {
    await delay(200)
    return {
      data: {
        id: 1,
        read: true,
        unreadCount: 1,
      },
    }
  },
}

export function getMockHandler(method: string, path: string): MockHandler | undefined {
  const cleanPath = path.split('?')[0] // 去掉 query 参数
  const key = `${method} ${cleanPath}`
  let handler: MockHandler | undefined

  // 精确匹配
  if (handlers[key]) {
    handler = handlers[key]
  } else {
    // 后缀匹配（支持动态路径如 /notifications/:id/read）
    for (const [hk, h] of Object.entries(handlers)) {
      const [hm, hp] = hk.split(' ')
      if (hm !== method) continue
      if (hp.endsWith('/*') && cleanPath.startsWith(hp.slice(0, -1))) { handler = h; break }
      if (hp.includes('*')) {
        const pattern = '^' + hp.replace(/\*/g, '[^/]+') + '$'
        if (new RegExp(pattern).test(cleanPath)) { handler = h; break }
      }
    }
  }

  if (!handler) return undefined

  // 用调试日志包裹 handler
  return async (params?: any) => {
    logMockRequest(method, cleanPath, params)
    try {
      const result = await handler!(params)
      logMockResponse(result?.data ?? result)
      return result
    } catch (err) {
      logMockError(err)
      throw err
    }
  }
}
