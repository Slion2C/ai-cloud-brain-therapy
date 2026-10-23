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
  LesionVisualization,
  HealthAdvice,
  CompanionAction,
  CompanionPlan,
  NotificationListResponse,
  MarkNotificationReadResponse,
  PatientInfo,
  PatientAccountSecurity,
  PatientAccountCredentialsRequest,
  TrainingConsentDetail,
  TrainingConsentScope,
  TrainingConsentSummary,
} from '@/types'

import { mockDoctors } from '@/mock/triage'

type MockHandler = (params?: any) => any

function delay(ms: number) {
  return new Promise(r => setTimeout(r, ms))
}

let trainingConsent: TrainingConsentSummary = {
  id: 101,
  caseId: 18,
  caseCode: 'CT-REAL-018',
  title: '胸部影像脱敏教学案例',
  caseType: 'EXAM_FINDINGS',
  scopes: ['TEXT', 'MEDIA', 'AI_PROCESSING'],
  grantedScopes: [],
  status: 'PENDING',
  caseRevision: 2,
  termsVersion: 'training-consent-v1',
  requestedAt: '2026-10-01T09:00:00',
  expiresAt: '2026-10-08T09:00:00',
  decidedAt: null,
  decisionReason: null,
}
let mockProfileCompleted = true
let mockProfilePhone = '13800138000'
let mockSecurityUsername = 'patient001'
let mockPasswordLoginEnabled = true
let mockUsernameConfigurable = false

function trainingConsentDetail(): TrainingConsentDetail {
  return { ...trainingConsent, previewText: '该案例由教师整理为脱敏教学材料，仅供登录学生端内部实训使用。预览不包含患者姓名、联系方式、挂号信息或原始附件位置。', mediaCount: 1,
    termsText: '仅用于登录学生端内部教学实训，不用于互联网公开展示。未选择的授权范围不会被系统使用。',
    withdrawalText: '您可以在授权仍有效时随时撤回；撤回后案例将停止用于新的学生作答，并清理教学派生数据。' }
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
    if (body?.privacyConsent !== true) {
      throw new Error('请先同意隐私与敏感个人信息处理说明')
    }
    if (body?.sensitiveDataConsent !== true) throw new Error('请单独同意敏感个人信息处理')
    if (!body?.captchaToken || !/^\d{6}$/.test(body?.captchaCode || '')) throw new Error('请先获取并输入6位短信验证码')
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
    const phoneLogin = body?.loginMode === 'PHONE_CODE'
    mockProfileCompleted = !phoneLogin
    if (phoneLogin && typeof body?.username === 'string') mockProfilePhone = body.username
    mockSecurityUsername = phoneLogin ? 'p_0123456789abcdef0123456789abcdef' : body?.username || 'patient001'
    mockPasswordLoginEnabled = !phoneLogin
    mockUsernameConfigurable = phoneLogin
    return {
      data: {
        token: 'patient-jwt-mock-' + Date.now(),
        newlyRegistered: phoneLogin,
        profileCompletionRequired: phoneLogin,
        patient: {
          id: 1,
          username: mockSecurityUsername,
          name: phoneLogin ? '' : '王小明',
          gender: phoneLogin ? '' : '男',
          age: phoneLogin ? null : 22,
          phone: phoneLogin ? body?.username : '138****5678',
          allergyHistory: '青霉素过敏',
          pastHistory: '无重大既往史',
          currentMedication: '无',
          profileCompleted: mockProfileCompleted,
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
        username: mockSecurityUsername,
        name: mockProfileCompleted ? '王小明' : '',
        gender: '男',
        age: 22,
        phone: mockProfilePhone,
        allergyHistory: '青霉素过敏',
        pastHistory: '无重大既往史',
        currentMedication: '无',
        profileCompleted: mockProfileCompleted,
      },
    }
  },

  'GET /api/patient/account-security': async (): Promise<{ data: PatientAccountSecurity }> => {
    await delay(200)
    return { data: { username: mockSecurityUsername, phone: mockProfilePhone,
      passwordLoginEnabled: mockPasswordLoginEnabled, usernameConfigurable: mockUsernameConfigurable,
      phoneBindingRequired: !/^1\d{10}$/.test(mockProfilePhone), phoneEditable: !/^1\d{10}$/.test(mockProfilePhone) } }
  },

  'POST /api/patient/account-credentials': async (body?: PatientAccountCredentialsRequest): Promise<{ data: LoginResponse }> => {
    await delay(300)
    if (!mockProfileCompleted) throw new Error('请先完善患者信息')
    if (!body?.captchaToken || !/^\d{6}$/.test(body?.captchaCode || '')) throw new Error('请先获取并输入6位短信验证码')
    let verifiedPhone = mockProfilePhone
    if (!/^1\d{10}$/.test(mockProfilePhone)) {
      if (!body?.phone || !/^1\d{10}$/.test(body.phone)) throw new Error('请填写有效的11位手机号')
      verifiedPhone = body.phone
    } else if (body?.phone && body.phone !== mockProfilePhone) throw new Error('请验证当前患者账号的手机号，更换手机号请前往个人资料')
    if (!body?.password || body.password.length < 8 || body.password.length > 64 || !/[A-Za-z]/.test(body.password) || !/\d/.test(body.password)) throw new Error('密码需为8–64位，且包含字母和数字')
    if (new TextEncoder().encode(body.password).length > 72) throw new Error('密码过长，请减少中文或特殊字符后重试')
    if (mockUsernameConfigurable) {
      if (!body.username || !/^[A-Za-z][A-Za-z0-9_]{3,31}$/.test(body.username)) throw new Error('登录账号格式不正确')
      mockSecurityUsername = body.username
    } else if (body.username && body.username !== mockSecurityUsername) throw new Error('登录账号已确定，不能修改')
    mockProfilePhone = verifiedPhone
    mockUsernameConfigurable = false
    mockPasswordLoginEnabled = true
    return { data: { token: 'patient-jwt-mock-' + Date.now(), profileCompletionRequired: false,
      patient: { id: 1, username: mockSecurityUsername, name: '王小明', phone: mockProfilePhone, profileCompleted: true } } }
  },

  'PUT /api/patient/info': async (body?: any): Promise<{ data: any }> => {
    await delay(400)
    mockProfileCompleted = true
    if (body?.phone) mockProfilePhone = body.phone
    return {
      data: {
        id: 1,
        username: mockSecurityUsername,
        name: body?.name || '王小明',
        phone: body?.phone || '13800000000',
        allergyHistory: body?.allergyHistory || '青霉素过敏',
        pastHistory: body?.pastHistory || '无重大既往史',
        currentMedication: body?.currentMedication || '无',
        profileCompleted: true,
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

  'GET /api/patient/health-trend': async (params?: { metric?: string; from?: string; to?: string }): Promise<{ data: HealthTrendItem[] }> => {
    await delay(300)
    const data: HealthTrendItem[] = [
        { date: '2026-06-23', measuredAt: '2026-06-23T08:00:00', metricKey: 'bloodPressure', metricName: '血压', metricValue: '120/80', valueText: '120/80', valueNumeric: null, unit: 'mmHg', referenceRange: { text: '90/60 - 140/90' }, source: 'DOCTOR_RECORD', recordedBy: '王医生', status: 'NORMAL' },
        { date: '2026-06-22', measuredAt: '2026-06-22T08:00:00', metricKey: 'bloodPressure', metricName: '血压', metricValue: '126/82', valueText: '126/82', valueNumeric: null, unit: 'mmHg', referenceRange: { text: '90/60 - 140/90' }, source: 'DOCTOR_RECORD', recordedBy: '王医生', status: 'NORMAL' },
        { date: '2026-06-21', measuredAt: '2026-06-21T08:00:00', metricKey: 'bloodPressure', metricName: '血压', metricValue: '138/88', valueText: '138/88', valueNumeric: null, unit: 'mmHg', referenceRange: { text: '90/60 - 140/90' }, source: 'DOCTOR_RECORD', recordedBy: '王医生', status: 'ABNORMAL' },
        { date: '2026-06-20', metricName: '血压', metricValue: '124/81', unit: 'mmHg', status: 'NORMAL' },
        { date: '2026-06-19', metricName: '血压', metricValue: '118/78', unit: 'mmHg', status: 'NORMAL' },
        { date: '2026-06-01', metricName: '血压', metricValue: '122/80', unit: 'mmHg', status: 'NORMAL' },
        { date: '2026-05-10', metricName: '血压', metricValue: '130/84', unit: 'mmHg', status: 'NORMAL' },
        { date: '2026-06-23', metricName: '心率', metricValue: '72', unit: 'bpm', status: 'NORMAL' },
        { date: '2026-06-22', metricName: '心率', metricValue: '76', unit: 'bpm', status: 'NORMAL' },
        { date: '2026-06-21', metricName: '心率', metricValue: '84', unit: 'bpm', status: 'ABNORMAL' },
        { date: '2026-06-20', metricName: '心率', metricValue: '74', unit: 'bpm', status: 'NORMAL' },
        { date: '2026-06-19', metricName: '心率', metricValue: '70', unit: 'bpm', status: 'NORMAL' },
        { date: '2026-06-01', metricName: '心率', metricValue: '73', unit: 'bpm', status: 'NORMAL' },
        { date: '2026-05-10', metricName: '心率', metricValue: '79', unit: 'bpm', status: 'NORMAL' },
        { date: '2026-06-23', metricName: '体温', metricValue: '36.5', unit: '℃', status: 'NORMAL' },
        { date: '2026-06-22', metricName: '体温', metricValue: '36.7', unit: '℃', status: 'NORMAL' },
        { date: '2026-06-21', metricName: '体温', metricValue: '37.3', unit: '℃', status: 'ABNORMAL' },
        { date: '2026-06-20', metricName: '体温', metricValue: '36.8', unit: '℃', status: 'NORMAL' },
        { date: '2026-06-19', metricName: '体温', metricValue: '36.4', unit: '℃', status: 'NORMAL' },
        { date: '2026-06-01', metricName: '体温', metricValue: '36.6', unit: '℃', status: 'NORMAL' },
        { date: '2026-05-10', metricName: '体温', metricValue: '36.8', unit: '℃', status: 'NORMAL' },
      ]
    const metric = params?.metric?.toLowerCase()
    const filtered = data.filter(item => {
      const metricMatch = !metric || item.metricKey?.toLowerCase() === metric || item.metricName.toLowerCase() === metric
      const date = item.date || item.measuredAt || ''
      return metricMatch && (!params?.from || date >= params.from) && (!params?.to || date <= params.to)
    })
    return { data: filtered }
  },

  // ===== AI 分诊 =====

  'POST /api/ai/consult/chat': async (body?: { sessionId: string; message: string; answers?: any[] }): Promise<{ data: ConsultChatResponse }> => {
    await delay(1000)
    // 仅返回后端实际字段，医生详情由后续 /api/doctor/* 查询补全
    const deptName = '呼吸内科'
    const doctorId = 1
    const doctorName = '张明华'
    return {
      data: {
        reply: '根据您描述的症状，建议优先就诊呼吸内科。\n\n推荐医生 **' + doctorName + '**，该医生在相关领域有丰富经验。',
        completed: true,
        draftTriageId: 1,
        recommendedDepartment: deptName,
        recommendedDoctor: doctorName,
        doctorId: doctorId,
        riskLevel: '中风险',
        evidence: '根据您描述的"胸闷气短"症状，与呼吸内科诊疗范围高度匹配。',
        modelUsed: false,
        mockUsed: true,
        ragHit: true,
         evidenceSummary: { gate: 'READY_FOR_REVIEW', evidenceMode: 'MIXED', claimCount: 1, supportedClaimCount: 1, validSourceCount: 1, conflict: false, reasonCodes: [], traceId: 'mock-triage-trace' },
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
        status: 'CONFIRMED',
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
        emergency: false,
        safetyMessage: 'AI 内容仅供辅助理解，不代表医生诊断。',
        evidence: '基于用户提交的症状描述生成。',
        generatedAt: new Date().toISOString(),
        modelUsed: false,
        evidenceSummary: { gate: 'READY_FOR_REVIEW', evidenceMode: 'MIXED', claimCount: 1, supportedClaimCount: 1, validSourceCount: 1, conflict: false, reasonCodes: [], traceId: 'mock-result-trace' },
        doctorConfirmed: false,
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
      { doctorId: 1, name: '张明华', departmentId: 1, departmentName: '呼吸内科', title: '主任医师', specialty: '肺部疾病、支气管镜、肺癌筛查', available: true, queueCount: 3, estimatedWaitMinutes: 30, timeSlots: ['09:30', '10:00', '10:30'] },
      { doctorId: 2, name: '李敏', departmentId: 1, departmentName: '呼吸内科', title: '副主任医师', specialty: '呼吸道感染、慢性咳嗽、哮喘', available: true, queueCount: 5, estimatedWaitMinutes: 45, timeSlots: ['09:00', '09:30', '14:00'] },
      { doctorId: 3, name: '王丽', departmentId: 1, departmentName: '呼吸内科', title: '主治医师', specialty: '感冒发热、咽炎、支气管炎', available: true, queueCount: 2, estimatedWaitMinutes: 20, timeSlots: ['10:00', '10:30', '14:30'] },
      { doctorId: 4, name: '陈建国', departmentId: 3, departmentName: '消化内科', title: '主任医师', specialty: '胃肠镜、肝胆疾病', available: true, queueCount: 4, estimatedWaitMinutes: 40, timeSlots: ['09:00', '09:30', '10:00'] },
      { doctorId: 5, name: '赵强', departmentId: 2, departmentName: '心内科', title: '主治医师', specialty: '高血压、冠心病', available: true, queueCount: 2, estimatedWaitMinutes: 20, timeSlots: ['10:00', '10:30', '14:00'] },
    ]
    if (params?.departmentId) {
      return { data: allDoctors.filter(d => d.departmentId === Number(params.departmentId)) }
    }
    return { data: allDoctors }
  },

  // 医生详情（通配匹配 /api/doctor/1 /api/doctor/5 等）
  'GET /api/doctor/*': async (_params?: any, path?: string): Promise<{ data: Doctor | null }> => {
    await delay(200)
    const doctorId = Number(path?.split('/').pop()) || 0
    const allDoctors: Doctor[] = [
      { doctorId: 1, name: '张明华', departmentId: 1, departmentName: '呼吸内科', title: '主任医师', specialty: '肺部疾病、支气管镜、肺癌筛查', available: true, queueCount: 3, estimatedWaitMinutes: 30, timeSlots: ['09:30', '10:00', '10:30'] },
      { doctorId: 2, name: '李敏', departmentId: 1, departmentName: '呼吸内科', title: '副主任医师', specialty: '呼吸道感染、慢性咳嗽、哮喘', available: true, queueCount: 5, estimatedWaitMinutes: 45, timeSlots: ['09:00', '09:30', '14:00'] },
      { doctorId: 3, name: '王丽', departmentId: 1, departmentName: '呼吸内科', title: '主治医师', specialty: '感冒发热、咽炎、支气管炎', available: true, queueCount: 2, estimatedWaitMinutes: 20, timeSlots: ['10:00', '10:30', '14:30'] },
      { doctorId: 4, name: '陈建国', departmentId: 3, departmentName: '消化内科', title: '主任医师', specialty: '胃肠镜、肝胆疾病', available: true, queueCount: 4, estimatedWaitMinutes: 40, timeSlots: ['09:00', '09:30', '10:00'] },
      { doctorId: 5, name: '赵强', departmentId: 2, departmentName: '心内科', title: '主治医师', specialty: '高血压、冠心病', available: true, queueCount: 2, estimatedWaitMinutes: 20, timeSlots: ['10:00', '10:30', '14:00'] },
    ]
    const doctor = allDoctors.find(d => d.doctorId === doctorId) || null
    return { data: doctor }
  },

  // ===== 挂号 =====

  'GET /api/registration/queue-estimate': async (params?: { doctorId?: number; visitDate?: string; timeSlot?: string }): Promise<{ data: QueueEstimate }> => {
    await delay(300)
    return {
      data: {
        doctorId: Number(params?.doctorId) || 1,
        queueAheadCount: 3,
        estimatedWaitMinutes: 30,
        estimatedStartTime: '08:30',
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

  'GET /api/registration/*/queue': async (): Promise<{ data: RegistrationDetail }> => {
    await delay(200)
    return { data: { registrationId: 1, registrationNo: 'REG202606230001D01', departmentName: '呼吸内科', doctorName: '张医生', queueNo: 'A001', status: 'PENDING', statusText: '待就诊', visitDate: '2026-06-23', visitTime: '09:30', clinicRoom: '门诊楼 3 层 301 诊室', queueAheadCount: 2, estimatedWaitMinutes: 20 } }
  },

  'POST /api/registration/*/check-in': async (): Promise<{ data: RegistrationDetail }> => {
    await delay(300)
    return { data: { registrationId: 1, registrationNo: 'REG202606230001D01', departmentName: '呼吸内科', doctorName: '张医生', queueNo: 'A001', status: 'CHECKED_IN', statusText: '已签到', visitDate: '2026-06-23', visitTime: '09:30', clinicRoom: '门诊楼 3 层 301 诊室', queueAheadCount: 2, estimatedWaitMinutes: 20, checkInAt: new Date().toISOString() } }
  },

  'PUT /api/registration/*/reschedule': async (body?: { visitDate?: string; timeSlot?: string }): Promise<{ data: RegistrationDetail }> => {
    await delay(300)
    return { data: { registrationId: 1, registrationNo: 'REG202606230001D01', departmentName: '呼吸内科', doctorName: '张医生', queueNo: 'A001', status: 'PENDING', statusText: '待就诊', visitDate: body?.visitDate || '2026-06-23', visitTime: body?.timeSlot || '09:30', clinicRoom: '门诊楼 3 层 301 诊室', queueAheadCount: 2, estimatedWaitMinutes: 20 } }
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
        { examId: 1, examNo: 'EXR202606230001', examItem: '胸部 CT', examType: 'RADIOLOGY', examTime: '2026-06-23T10:30:00', summary: '胸部 CT 未见明显异常', abnormalFlags: '未见明显异常', doctorInterpretation: '建议结合临床症状随访', aiInterpretation: 'AI 辅助解释内容', source: 'EXAM_DOCTOR_ENTRY', sourceLabel: '检查医生录入', departmentName: '影像科', doctorName: '王医生', createdAt: '2026-06-23 11:00' },
      ],
    }
  },

  'GET /api/exam-result/detail/*': async (): Promise<{ data: ExamResultDetail }> => {
    await delay(300)
    return {
      data: {
        examId: 1,
        examNo: 'EXR202606230001',
        examItem: '胸部 CT',
        examType: 'RADIOLOGY',
        examTime: '2026-06-23T10:30:00',
        summary: '胸部 CT 未见明显异常',
        abnormalFlags: '未见明显异常',
        doctorInterpretation: '建议结合临床症状随访',
        aiInterpretation: 'AI 辅助解释内容',
        source: 'EXAM_DOCTOR_ENTRY',
        sourceLabel: '检查医生录入',
        departmentName: '影像科',
        doctorName: '王医生',
        createdAt: '2026-06-23 11:00',
        reportStatus: 'PUBLISHED', reportVersion: 1, publishedAt: '2026-06-23T11:00:00', reviewedAt: '2026-06-23T10:55:00', reviewedBy: '王医生', criticalFlag: false, lesionViewStatus: 'READY',
      },
    }
  },

  // ===== 检验结果 =====

  'GET /api/lab-result/list': async (): Promise<{ data: LabResultSummary[] }> => {
    await delay(300)
    return {
      data: [
        { labId: 1, labNo: 'LAB202606230001', labItemName: '血常规', sampleType: '静脉血', labTime: '2026-06-23T11:00:00', resultSummary: '白细胞轻度升高', abnormalFlags: '白细胞偏高', doctorInterpretation: '提示可能存在感染或炎症反应', aiInterpretation: 'AI 辅助解释内容', source: 'LAB_DOCTOR_ENTRY', sourceLabel: '检验医生录入', departmentName: '检验科', doctorName: '李医生', createdAt: '2026-06-23 11:30' },
      ],
    }
  },

  'GET /api/lab-result/detail/*': async (): Promise<{ data: LabResultDetail }> => {
    await delay(300)
    return {
      data: {
        labId: 1,
        labNo: 'LAB202606230001',
        labItemName: '血常规',
        sampleType: '静脉血',
        labTime: '2026-06-23T11:00:00',
        resultSummary: '白细胞轻度升高',
        abnormalFlags: '白细胞偏高',
        doctorInterpretation: '提示可能存在感染或炎症反应',
        aiInterpretation: 'AI 辅助解释内容',
        source: 'LAB_DOCTOR_ENTRY',
        sourceLabel: '检验医生录入',
        departmentName: '检验科',
        doctorName: '李医生',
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

  'GET /api/exam-result/detail/*/lesion-view': async (): Promise<{ data: LesionVisualization }> => {
    await delay(220)
    return {
      data: {
        status: 'READY',
        modelKey: 'human-neutral-v1',
        coordinateSystem: 'ANATOMICAL_NORMALIZED_V1',
        lesions: [{
          lesionId: 'L1',
          organ: 'LUNG',
          side: 'LEFT',
          positionLabel: '左肺上叶',
          coordinates: { x: 0.24, y: 0.54, z: 0.12 },
          measurementText: '最大径约 7 mm',
          description: '左肺上叶结节样高密度影',
          doctorNote: '建议结合临床情况随访',
          source: 'DOCTOR_CONFIRMED',
          status: 'CONFIRMED',
        }],
        message: null,
      },
    }
  },

  // ===== AI 健康副驾 =====

  'POST /api/ai/patient/companion/plan': async (body?: { feeling?: string; focus?: string; completedActionIds?: string[] }): Promise<{ data: CompanionPlan }> => {
    await delay(900)
    const feeling = body?.feeling?.trim() || '今天整体状态还可以'
    const focus = body?.focus || '综合恢复'
    const hasSymptom = /胸闷|气短|咳嗽|发热|疼|痛|头晕|心悸/.test(feeling)
    const actions: CompanionAction[] = [
      {
        id: 'check-in',
        title: '完成一次状态记录',
        description: hasSymptom ? '用 30 秒记录症状强度和出现时间，方便复诊时准确描述变化。' : '用 30 秒记录精力、睡眠和不适感，连续记录比单次感觉更有参考价值。',
        duration: '30 秒',
        type: 'observe',
      },
      {
        id: 'medication',
        title: '核对今日用药',
        description: '按医生处方核对药名和频次，不根据 AI 建议自行增减药量。',
        duration: '1 分钟',
        type: 'care',
      },
      {
        id: 'recovery',
        title: focus === '睡眠' ? '今晚提前 30 分钟准备入睡' : '安排一段低强度活动',
        description: focus === '睡眠' ? '睡前减少屏幕和咖啡因，让身体收到明确的休息信号。' : '在身体允许的范围内散步或拉伸 10 分钟，以舒适为准。',
        duration: '10 分钟',
        type: 'act',
      },
    ]
    const plan: CompanionPlan = {
      greeting: hasSymptom ? '我注意到你提到了不适，先把今天的状态照顾好。' : '今天先做三件小事，让健康管理变得轻一点。',
      summary: hasSymptom ? `你描述了「${feeling}」。建议先观察变化，再决定是否需要提前联系医生。` : `结合你的近期就诊记录和「${focus}」目标，今天适合保持节奏、留下可追踪的记录。`,
      focus,
      confidence: hasSymptom ? 82 : 88,
      generatedAt: new Date().toISOString(),
      actions,
      signals: hasSymptom ? ['症状是否在休息后缓解', '是否出现呼吸困难、持续胸痛或明显乏力', '体温和心率是否有新的异常变化'] : ['今晚入睡时间', '活动后的舒适程度', '明天醒来的精力评分'],
      questions: ['这次不适从什么时候开始？', '什么活动会让它加重或缓解？', '我是否按处方完成了今天的用药？'],
      evidence: [
        { label: '近期检查', value: '胸部 CT 未见明显异常', source: '检查结果 · 2026-06-23' },
        { label: '当前处方', value: '阿司匹林肠溶片 · 每日 1 次', source: '处方记录 · 2026-06-23' },
        { label: '健康趋势', value: '血压 120/80 mmHg · 正常', source: '健康趋势 · 2026-06-23' },
      ],
      safetyNote: '健康副驾只帮助整理信息和安排行动，不能替代医生诊断。若出现持续胸痛、呼吸困难、意识异常等情况，请立即拨打 120 或前往急诊。',
      modelUsed: false,
      mockUsed: true,
    }
    return { data: plan }
  },

  // ===== 通知 =====

  'GET /api/training/patient/training-consents': async (): Promise<{ data: TrainingConsentSummary[] }> => {
    await delay(220)
    return { data: [trainingConsent] }
  },

  'GET /api/training/patient/training-consents/*': async (): Promise<{ data: TrainingConsentDetail }> => {
    await delay(180)
    return { data: trainingConsentDetail() }
  },

  'POST /api/training/patient/training-consents/*/decision': async (body?: { decision?: 'CONSENT' | 'DECLINE'; scopes?: TrainingConsentScope[] }): Promise<{ data: TrainingConsentSummary }> => {
    await delay(350)
    if (trainingConsent.status !== 'PENDING') throw new Error('该授权申请已处理或已过期')
    if (body?.decision === 'CONSENT') {
      if (!body.scopes?.includes('TEXT')) throw new Error('请至少选择文字材料范围')
      trainingConsent = { ...trainingConsent, status: 'CONSENTED', grantedScopes: [...body.scopes], decidedAt: new Date().toISOString() }
    } else if (body?.decision === 'DECLINE') {
      trainingConsent = { ...trainingConsent, status: 'DECLINED', grantedScopes: [], decidedAt: new Date().toISOString(), decisionReason: '患者拒绝授权' }
    } else throw new Error('决定只能是同意或拒绝')
    return { data: trainingConsent }
  },

  'POST /api/training/patient/training-consents/*/withdraw': async (): Promise<{ data: TrainingConsentSummary }> => {
    await delay(350)
    if (trainingConsent.status !== 'CONSENTED') throw new Error('只有有效授权可以撤回')
    trainingConsent = { ...trainingConsent, status: 'WITHDRAWN', decidedAt: new Date().toISOString() }
    return { data: trainingConsent }
  },

  'GET /api/notifications': async (): Promise<{ data: NotificationListResponse }> => {
    await delay(200)
    return {
      data: {
        unreadCount: 2,
        messages: [
          { id: 1, eventId: 'NOTIFY-001', messageType: 'EXAM_RESULT_COMPLETED', title: '检查结果已完成', content: '胸部 CT 结果已完成，请查看报告详情', status: 'READ', readAt: '2026-06-23 12:30', deliveryStatus: 'DELIVERED', createdAt: '2026-06-23 12:00' },
          { id: 6, eventId: 'NOTIFY-CONSENT-001', messageType: 'TRAINING_CONSENT_REQUEST', title: '教学案例使用申请', content: '有一项教学案例使用申请待确认，请登录患者端查看详情。', status: 'DELIVERED', readAt: null, deliveryStatus: 'DELIVERED', createdAt: '2026-10-01 09:00', priority: 'NORMAL', targetType: 'TRAINING_CONSENT', targetPath: '/profile/training-consents' },
          { id: 2, eventId: 'NOTIFY-002', messageType: 'REGISTRATION_REMINDER', title: '就诊提醒', content: '您明天 09:30 在呼吸内科就诊，请准时到达', status: 'DELIVERED', readAt: null, deliveryStatus: 'DELIVERED', createdAt: '2026-06-22 10:00', priority: 'NORMAL', targetType: 'REGISTRATION', targetPath: '/records' },
          { id: 3, eventId: 'NOTIFY-003', messageType: 'PRESCRIPTION_DISPENSED', title: '处方已发药', content: '处方 RX202606230001 已发药，请按时服药', status: 'READ', readAt: '2026-06-24 14:30', deliveryStatus: 'DELIVERED', createdAt: '2026-06-24 14:00' },
          { id: 4, eventId: 'NOTIFY-004', messageType: 'MEDICAL_RECORD_CREATED', title: '电子病历已生成', content: '本次就诊电子病历已生成，可随时查看', status: 'DELIVERED', readAt: null, deliveryStatus: 'DELIVERED', createdAt: '2026-06-24 15:30', priority: 'NORMAL', targetType: 'MEDICAL_RECORD', targetPath: '/records/medical' },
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

  'POST /api/notifications/*/ack': async (): Promise<{ data: any }> => {
    await delay(200)
    return { data: { id: 1, status: 'ACKED', readAt: new Date().toISOString() } }
  },
}

export function getMockHandler(method: string, path: string): any {
  let cleanPath = path.split('?')[0] // 去掉 query 参数
  // 患者授权接口保留 /api/patient/... 作为对外路径；mock 内部复用 training 命名空间。
  cleanPath = cleanPath.replace(/^\/api\/patient\/training-consents(?=\/|$)/, '/api/training/patient/training-consents')
  const key = `${method} ${cleanPath}`
  let handler: MockHandler | undefined

  // 精确匹配
  if (handlers[key]) {
    handler = handlers[key]
  } else {
    // 后缀匹配（支持动态路径如 /notifications/:id/read）
    let bestScore = -1
    for (const [hk, h] of Object.entries(handlers)) {
      const [hm, hp] = hk.split(' ')
      if (hm !== method) continue
      if (hp.endsWith('/*') && cleanPath.startsWith(hp.slice(0, -1))) {
        const score = hp.length - 1
        if (score > bestScore) { handler = h; bestScore = score }
        continue
      }
      if (hp.includes('*')) {
        const pattern = '^' + hp.replace(/\*/g, '[^/]+') + '$'
        if (new RegExp(pattern).test(cleanPath)) {
          const score = hp.replace(/\*/g, '').length
          if (score > bestScore) { handler = h; bestScore = score }
        }
      }
    }
  }

  if (!handler) return undefined

  // 用调试日志包裹 handler
  return async (params?: any) => {
    try {
      const result = await handler!(params)
      if (!cleanPath.startsWith('/api/patient/account-')) console.log(`[Mock] ${method} ${cleanPath}`, result?.data ?? result)
      return result
    } catch (err) {
      console.error(`[Mock] ❌ ${method} ${cleanPath}`, err)
      throw err
    }
  }
}
