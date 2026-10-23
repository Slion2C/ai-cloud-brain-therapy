// ================================================================
// Mock 数据处理器注册表
// 严格对齐 docs/api/admin-api.md
// ================================================================

import { mockUsers } from '@/mock/users'
import { mockPatients, mockPatientRegistrations, mockPatientMedicalRecords, mockExamOrders, mockPrescriptions } from '@/mock/patients'
import { mockDoctors } from '@/mock/doctors'
import { mockDepartments } from '@/mock/departments'
import { mockSchedules } from '@/mock/schedules'
import { mockDrugs } from '@/mock/drugs'
import { mockDocuments } from '@/mock/documents'
import { mockAiLogs } from '@/mock/ai-logs'
import { mockExamItems, mockLabItems } from '@/mock/exam-lab'
import { mockNotificationTemplates, mockNotificationAudit } from '@/mock/notification'
import { mockDeviceCategories, mockDeviceGroups, mockDevices, mockDeviceMaintenanceRecords, mockDeviceUsageRecords, mockDeviceStatistics } from '@/mock/device'
import { mockDashboardStats, mockStatisticsOverview, mockDoctorRankings, mockDepartmentStats, mockPharmacyStats } from '@/mock/statistics'
import { mockAdminAccounts } from '@/mock/admin-accounts'
import { mockAiPrompts, mockDiseaseRules, mockIndicatorRules } from '@/mock/system'
import { mockRbacRoles, mockRbacMenus, mockRbacPermissions } from '@/mock/rbac'

type Handler = (params: Record<string, any>) => any

// ---- 辅助函数 ----
function mapItems(items: any[], mapper: (...args: any[]) => any) {
  return items.map(mapper)
}
function list(items: any[]) {
  return { items }
}

const now = () => new Date().toISOString()

const mockCriticalRules: any[] = []
const mockDrugKnowledge: any[] = []
const mockDrugInteractions: any[] = []

const handlers: Record<string, Handler> = {

  // ================================================================
  // 认证
  // ================================================================
  'POST /api/admin/login': (params) => {
    const { username, password } = params
    if (username !== 'admin' || password !== 'admin123') {
      throw new Error('用户名或密码错误')
    }
    return {
      token: 'admin-jwt',
      admin: { id: 1, username: 'admin', name: '系统管理员', roleId: 'admin', enabled: true },
    }
  },

  // ================================================================
  // 患者管理
  // ================================================================
  'GET /api/admin/users/patients': () => list(mapItems(mockUsers, (u: any) => ({
    patientId: u.id,
    username: u.account,
    name: u.name,
    phone: u.phone,
    age: u.age || 35,
    gender: u.gender || '男',
    enabled: u.status === 'active',
  }))),
  'POST /api/admin/patient/save': (p) => ({
    patientId: p.patientId || Date.now(),
    username: p.username,
    name: p.name,
    enabled: true,
  }),
  'POST /api/admin/patient/status': (p) => ({
    patientId: p.patientId,
    enabled: p.enabled,
  }),

  // ================================================================
  // 患者管理增强（多条件查询 + 详情 + 统计数据）
  // ================================================================
  'GET /api/admin/patients': (params) => {
    let result = mapItems(mockPatients, (p: any) => {
      const regs = mockPatientRegistrations.filter((r: any) => r.patientId === p.patientId)
      const completedRegs = regs.filter((r: any) => r.status === 'COMPLETED')
      const records = mockPatientMedicalRecords.filter((r: any) => r.patientId === p.patientId)
      return {
        patientId: p.patientId,
        username: p.username,
        name: p.name,
        phone: p.phone,
        age: p.age,
        gender: p.gender,
        enabled: p.enabled,
        lastRegistration: regs.length > 0 ? regs[regs.length - 1].visitDate : null,
        lastVisit: completedRegs.length > 0 ? completedRegs[completedRegs.length - 1].visitDate : null,
        regCount: regs.length,
      }
    })
    // 多条件过滤
    if (params.keyword) {
      const kw = params.keyword.toLowerCase()
      result = result.filter((p: any) => p.name.toLowerCase().includes(kw) || p.phone.includes(kw))
    }
    if (params.gender && params.gender !== 'all') result = result.filter((p: any) => p.gender === params.gender)
    if (params.ageMin !== undefined) result = result.filter((p: any) => p.age >= Number(params.ageMin))
    if (params.ageMax !== undefined) result = result.filter((p: any) => p.age <= Number(params.ageMax))
    if (params.status && params.status !== 'all') result = result.filter((p: any) => p.enabled === (params.status === 'true'))
    if (params.startDate) result = result.filter((p: any) => p.lastRegistration >= params.startDate)
    if (params.endDate) result = result.filter((p: any) => p.lastRegistration <= params.endDate)
    return { items: result }
  },
  'GET /api/admin/patients/statistics': () => {
    const now = new Date()
    const monthStart = new Date(now.getFullYear(), now.getMonth(), 1)
    const newThisMonth = mockPatients.filter((p: any) => new Date(p.createdAt) >= monthStart).length
    const activeRegs = mockPatientRegistrations.filter((r: any) => r.status === 'COMPLETED' || r.status === 'IN_PROGRESS')
    const maleCount = mockPatients.filter((p: any) => p.gender === '男').length
    const femaleCount = mockPatients.filter((p: any) => p.gender === '女').length
    return {
      data: {
        totalPatients: mockPatients.length,
        newThisMonth,
        visitThisMonth: activeRegs.length,
        maleCount,
        femaleCount,
        unknownGenderCount: mockPatients.length - maleCount - femaleCount,
      },
    }
  },
  'GET /api/admin/patients/{patientId}': (params) => {
    const p = mockPatients.find((p: any) => p.patientId === Number(params.patientId))
    if (!p) return { code: 404, message: '患者不存在' }
    return { data: { ...p } }
  },
  'GET /api/admin/patients/{patientId}/registrations': (params) => {
    const regs = mockPatientRegistrations
      .filter((r: any) => r.patientId === Number(params.patientId))
      .map((r: any) => ({
        registrationId: r.registrationId,
        registrationNo: r.registrationNo,
        departmentName: r.departmentName,
        doctorName: r.doctorName,
        visitDate: r.visitDate,
        timeSlot: r.timeSlot,
        status: r.status,
        feeAmount: r.feeAmount,
        paymentMethod: r.paymentMethod,
        queueNo: r.queueNo,
        createdAt: r.createdAt,
      }))
    return { items: regs }
  },
  'GET /api/admin/patients/{patientId}/medical-records': (params) => {
    const records = mockPatientMedicalRecords
      .filter((r: any) => r.patientId === Number(params.patientId))
      .map((r: any) => ({
        recordId: r.recordId,
        visitTime: r.visitTime,
        departmentName: r.departmentName,
        doctorName: r.doctorName,
        chiefComplaint: r.chiefComplaint,
        diagnosis: r.diagnosis,
        treatmentAdvice: r.treatmentAdvice,
        aiGenerated: r.aiGenerated,
        doctorConfirmed: r.doctorConfirmed,
      }))
    return { items: records }
  },
  'PUT /api/admin/patients/{patientId}': (params) => {
    const idx = mockPatients.findIndex((p: any) => p.patientId === Number(params.patientId))
    if (idx === -1) return { code: 404, message: '患者不存在' }
    // 更新可编辑字段
    const editable = ['name', 'phone', 'gender', 'age', 'allergyHistory', 'pastHistory', 'currentMedication']
    for (const field of editable) {
      if (params[field] !== undefined) (mockPatients as any)[idx][field] = params[field]
    }
    return { data: { ...mockPatients[idx] }, message: '更新成功' }
  },
  'GET /api/admin/patients/{patientId}/exam-orders': (params) => {
    const orders = mockExamOrders
      .filter((o: any) => o.patientId === Number(params.patientId))
      .map((o: any) => ({
        orderId: o.orderId,
        orderNo: o.orderNo,
        itemName: o.itemName,
        category: o.category,
        doctorName: o.doctorName,
        status: o.status,
        result: o.result,
        createdAt: o.createdAt,
      }))
    return { items: orders }
  },
  'GET /api/admin/prescriptions/{prescriptionId}/detail': (params) => {
    const p = mockPrescriptions.find((p: any) => p.prescriptionId === Number(params.prescriptionId))
    if (!p) return null
    return {
      data: {
        prescriptionId: p.prescriptionId,
        prescriptionNo: p.prescriptionNo,
        diagnosis: p.diagnosis,
        doctorName: p.doctorName,
        doctorTitle: p.doctorTitle,
        departmentName: p.departmentName,
        status: p.status,
        statusLabel: p.status === 'DISPENSED' ? '已发药' : p.status === 'PENDING_DISPENSE' ? '待发药' : p.status === 'COMPLETED' ? '已完成' : '已开具',
        reviewRiskLevel: '低风险',
        reviewResult: '审核通过',
        reviewSuggestion: '',
        createdAt: p.createdAt,
        items: p.items.map((item: any) => ({
          itemId: item.itemId,
          drugName: item.drugName,
          specification: item.specification,
          dosage: item.dosage,
          frequency: item.frequency,
          usageMethod: item.usageMethod,
          quantity: item.quantity,
          notes: item.notes,
        })),
      },
    }
  },
  'GET /api/admin/patients/{patientId}/prescriptions': (params) => {
    const pres = mockPrescriptions
      .filter((p: any) => p.patientId === Number(params.patientId))
      .map((p: any) => ({
        prescriptionId: p.prescriptionId,
        prescriptionNo: p.prescriptionNo,
        diagnosis: p.diagnosis,
        doctorName: p.doctorName,
        doctorTitle: p.doctorTitle,
        departmentName: p.departmentName,
        status: p.status,
        statusLabel: p.status === 'DISPENSED' ? '已发药' : p.status === 'PENDING_DISPENSE' ? '待发药' : p.status === 'COMPLETED' ? '已完成' : '已开具',
        createdAt: p.createdAt,
        items: p.items.map((item: any) => ({
          itemId: item.itemId,
          drugName: item.drugName,
          specification: item.specification,
          dosage: item.dosage,
          frequency: item.frequency,
          usageMethod: item.usageMethod,
          quantity: item.quantity,
          notes: item.notes,
        })),
      }))
    return { items: pres }
  },

  // ================================================================
  // 医生账号管理
  // ================================================================
  'GET /api/admin/users/doctors': () => list(mapItems(mockDoctors, (d: any, i: number) => ({
    doctorAccountId: i + 1,
    username: `doctor00${i + 1}`,
    name: d.name,
    roleId: 'doctor',
    roleName: '门诊医生',
    departmentName: d.dept,
    title: d.title,
    linkedDoctorId: i + 1,
    enabled: d.status === 'active',
  }))),
  'GET /api/admin/training/overview': () => ({
    casesByStatus: { DRAFT: 2, PUBLISHED: 3, RETIRED: 1 },
    casesByType: { EXAM_FINDINGS: 4, STAGED: 2 },
    draftsAwaitingPrivacy: 1,
    students: 3, enabledStudents: 2,
    attemptsStarted: 3, attemptsSubmitted: 2, submittedLast7Days: 2,
    activeInvites: 1,
  }),
  'GET /api/admin/training/cases': () => list([
    { id: 1, caseCode: 'TC-202609-001', title: '右下肺斑片影判读', caseType: 'EXAM_FINDINGS', category: 'ABNORMAL', provenanceType: 'AUTHORIZED_DEIDENTIFIED', status: 'PUBLISHED', createdBy: 2, createdByName: '李医生', publishedAt: '2026-09-18T10:00:00', privacyConfirmedBy: 2, privacyConfirmedByName: '李医生', privacyConfirmedAt: '2026-09-18T09:50:00', startedCount: 3, submittedCount: 2, updatedAt: '2026-09-18T10:00:00' },
    { id: 2, caseCode: 'TC-202609-002', title: '发热伴咳嗽（分阶段）', caseType: 'STAGED', category: 'ABNORMAL', provenanceType: 'FICTIONAL', status: 'DRAFT', createdBy: 3, createdByName: '王医生', publishedAt: null, privacyConfirmedBy: null, privacyConfirmedByName: null, privacyConfirmedAt: null, startedCount: 0, submittedCount: 0, updatedAt: '2026-09-22T15:20:00' },
    { id: 3, caseCode: 'TC-202609-003', title: '正常胸片', caseType: 'EXAM_FINDINGS', category: 'NORMAL', provenanceType: 'FICTIONAL', status: 'RETIRED', createdBy: 2, createdByName: '李医生', publishedAt: '2026-09-10T08:00:00', privacyConfirmedBy: 2, privacyConfirmedByName: '李医生', privacyConfirmedAt: '2026-09-10T07:55:00', startedCount: 1, submittedCount: 1, updatedAt: '2026-09-20T12:00:00' },
  ]),
  'POST /api/admin/training/cases/{id}/retire': (p) => ({ id: Number(p.id), status: 'RETIRED' }),
  'GET /api/admin/training/invites': () => list([
    { id: 1, label: '2026 秋季影像实训', maxUses: 40, usedCount: 2, expiresAt: '2026-10-31T23:59:00', enabled: true, createdAt: '2026-09-19T08:00:00', code: null, creatorType: 'DOCTOR' },
    { id: 2, label: '试运行场次', maxUses: 5, usedCount: 5, expiresAt: '2026-09-15T23:59:00', enabled: false, createdAt: '2026-09-01T08:00:00', code: null, creatorType: 'ADMIN' },
  ]),
  'POST /api/admin/training/invites': (p) => ({
    id: Date.now(), label: p.label, maxUses: p.maxUses, usedCount: 0, expiresAt: p.expiresAt,
    enabled: true, createdAt: now(), code: 'MOCK' + Math.random().toString(36).slice(2, 8).toUpperCase(), creatorType: 'ADMIN',
  }),
  'PUT /api/admin/training/invites/{id}': (p) => ({
    id: Number(p.id), label: p.label ?? '场次', maxUses: p.maxUses ?? 40, usedCount: 0, expiresAt: p.expiresAt ?? '2026-10-31T23:59:00',
    enabled: p.enabled ?? true, createdAt: now(), code: null, creatorType: 'ADMIN',
  }),
  'GET /api/admin/training/students': () => list([
    { doctorAccountId: 101, username: 'S01', enabled: true, createdAt: '2026-09-20T09:12:00', trainingInviteId: 1, inviteLabel: '2026 秋季影像实训', startedCount: 2, submittedCount: 1 },
    { doctorAccountId: 102, username: 'S02', enabled: true, createdAt: '2026-09-20T09:15:00', trainingInviteId: 1, inviteLabel: '2026 秋季影像实训', startedCount: 1, submittedCount: 1 },
    { doctorAccountId: 103, username: 'S03', enabled: false, createdAt: '2026-09-21T14:02:00', trainingInviteId: null, inviteLabel: null, startedCount: 0, submittedCount: 0 },
  ]),
  'POST /api/admin/training/students/{id}/status': (p) => ({ doctorAccountId: Number(p.id), enabled: p.enabled }),
  'POST /api/admin/doctor-account/save': (p) => ({
    doctorAccountId: p.doctorAccountId || Date.now(),
    username: p.username,
    roleId: p.roleId,
    enabled: true,
  }),
  'POST /api/admin/doctor-account/status': (p) => ({
    doctorAccountId: p.doctorAccountId,
    enabled: p.enabled,
  }),

  // ================================================================
  // 管理员账号
  // ================================================================
  'GET /api/admin/users/admins': () => {
    return list(mapItems(mockAdminAccounts, (a: any) => ({
      adminId: a.id,
      username: a.account,
      name: a.name,
      roleId: a.role,
      roleName: a.role,
      enabled: a.status === 'active',
    })))
  },
  'GET /api/admin/admin-accounts': () => list(mapItems(mockAdminAccounts, (a: any) => ({
    adminAccountId: a.id,
    username: a.account,
    name: a.name,
    roleId: a.role,
    roleName: a.role,
    enabled: a.status === 'active',
  }))),
  'POST /api/admin/admin-accounts/save': (p) => ({ data: p }),
  'POST /api/admin/admin-accounts/status': (p) => ({ data: p }),

  // ================================================================
  // 科室管理
  // ================================================================
  'GET /api/admin/departments': () => list(mapItems(mockDepartments, (d: any) => ({
    departmentId: Number(d.id?.toString().replace('dept-', '')) || 999,
    name: d.name,
    description: d.intro || '',
    enabled: d.status === 'active',
  }))),
  'POST /api/admin/department/save': (p) => ({
    departmentId: p.departmentId || Date.now(),
    name: p.name,
    enabled: true,
  }),
  'POST /api/admin/department/status': (p) => ({
    departmentId: p.departmentId,
    enabled: p.enabled,
  }),

  // ================================================================
  // 排班管理
  // ================================================================
  'GET /api/admin/doctors': () => list(mapItems(mockDoctors, (d: any, i: number) => ({
    doctorId: i + 1,
    name: d.name,
    departmentId: Number(d.dept?.replace('dept-', '')) || 1,
    departmentName: d.dept,
    title: d.title,
    specialty: d.specialty,
    enabled: d.status === 'active',
  }))),
  'GET /api/admin/schedules': () => list(mapItems(mockSchedules, (s: any) => ({
    scheduleId: Number(s.id?.replace('sch-', '')) || s.id,
    doctorId: 1,
    doctorName: s.doctor,
    departmentName: s.dept || '',
    scheduleDate: s.date,
    timeSlot: s.timeSlot,
    totalQuota: s.maxCount,
    leftQuota: s.maxCount - (s.booked || 0),
    enabled: s.status === 'active',
  }))),
  'POST /api/admin/schedule/save': (p) => ({
    scheduleId: p.scheduleId || Date.now(),
    doctorId: p.doctorId,
    scheduleDate: p.scheduleDate,
    timeSlot: p.timeSlot,
    enabled: true,
  }),
  'POST /api/admin/schedule/status': (p) => ({
    scheduleId: p.scheduleId,
    enabled: p.enabled,
  }),
  'POST /api/admin/schedule/delete': (p) => ({
    success: true,
    scheduleId: p.scheduleId,
  }),
  'POST /api/admin/schedule/ai-generate': (p) => {
    const results = []
    const startDate = new Date(p.startDate || '2026-06-23')
    const days = p.days || 7
    const slots = p.timeSlots || ['08:00-12:00', '14:00-17:00']
    for (let i = 0; i < days; i++) {
      const d = new Date(startDate)
      d.setDate(d.getDate() + i)
      const dateStr = d.toISOString().slice(0, 10)
      for (const ts of slots) {
        results.push({
          doctorId: p.doctorId,
          scheduleDate: dateStr,
          timeSlot: ts,
          totalQuota: p.totalQuota || 30,
          suggestionReason: '按常规门诊容量生成',
        })
      }
    }
    return results
  },

  // ================================================================
  // 药品/库存管理
  // ================================================================
  // Mock mode keeps drug knowledge empty: dose limits and interactions come from pharmacists, not demo data.
  'GET /api/admin/system-config/diagnosis-codes': () => ({ data: [] }),
  'GET /api/admin/drugs/knowledge': () => ({ data: mockDrugKnowledge }),
  'GET /api/admin/drugs/knowledge/interactions': () => ({ data: mockDrugInteractions }),
  'POST /api/admin/drugs/knowledge': (p) => {
    if (!p?.genericName?.trim() || !p?.source?.trim()) return { code: 400, message: '请填写通用名和依据' }
    const saved = { ...p, id: p.id ?? mockDrugKnowledge.length + 1, updatedAt: new Date().toISOString() }
    const i = mockDrugKnowledge.findIndex(d => d.id === saved.id); if (i >= 0) mockDrugKnowledge[i] = saved; else mockDrugKnowledge.push(saved)
    return { data: saved }
  },
  'POST /api/admin/drugs/knowledge/interactions': (p) => {
    if (!p?.subjectA?.trim() || !p?.subjectB?.trim() || !p?.source?.trim()) return { code: 400, message: '请填写两方药品和依据' }
    const saved = { ...p, id: p.id ?? mockDrugInteractions.length + 1, updatedAt: new Date().toISOString() }
    const i = mockDrugInteractions.findIndex(d => d.id === saved.id); if (i >= 0) mockDrugInteractions[i] = saved; else mockDrugInteractions.push(saved)
    return { data: saved }
  },
  'GET /api/admin/drugs': () => list(mapItems(mockDrugs, (d: any) => ({
    drugId: d.id,
    drugName: d.name,
    specification: d.spec || '',
    stockQuantity: d.stock ?? 0,
    warningThreshold: Math.floor((d.stock ?? 100) * 0.2),
    enabled: d.status !== 'inactive',
  }))),
  'POST /api/admin/drug/save': (p) => ({
    drugId: p.drugId || Date.now(),
    drugName: p.drugName,
    enabled: true,
  }),
  'POST /api/admin/drug/status': (p) => ({
    drugId: p.drugId,
    enabled: p.enabled,
  }),

  // ================================================================
  // 检查/检验项目管理
  // ================================================================
  'GET /api/admin/exam-items': () => list(mapItems(mockExamItems, (e: any) => ({
    itemId: e.id,
    itemName: e.name,
    category: e.category,
    price: e.price,
    enabled: e.status === 'active',
  }))),
  // Mock mode keeps the rule list empty: thresholds come from the lab department, not from demo data.
  'GET /api/admin/lab-items/critical-rules': () => ({ data: mockCriticalRules }),
  'POST /api/admin/lab-items/critical-rules': (p) => {
    if (!p?.unit?.trim()) return { code: 400, message: '请填写单位（结果单位不同不会换算比对）' }
    if (p.criticalLow == null && p.criticalHigh == null) return { code: 400, message: '请至少填写危急值下限或上限' }
    if (!p?.basis?.trim()) return { code: 400, message: '请填写制度依据（如本院危急值管理制度及版本），最多255字' }
    const saved = { ...p, id: p.id ?? mockCriticalRules.length + 1, enabled: p.enabled !== false, updatedAt: new Date().toISOString() }
    const i = mockCriticalRules.findIndex(r => r.id === saved.id)
    if (i >= 0) mockCriticalRules[i] = saved; else mockCriticalRules.push(saved)
    return { data: saved }
  },
  'GET /api/admin/lab-items': () => list(mapItems(mockLabItems, (l: any) => ({
    itemId: l.id,
    itemName: l.name,
    sampleType: l.sampleType,
    price: l.price,
    enabled: l.status === 'active',
  }))),

  // ================================================================
  // AI 日志
  // ================================================================
  'GET /api/admin/ai-logs': () => list(mapItems(mockAiLogs, (l: any) => ({
    id: l.id,
    scene: (l.module || l.scene || '').replace(/\s+/g, '_').toUpperCase(),
    model: 'Qwen/Qwen2.5-72B-Instruct',
    modelUsed: true,
    mockUsed: !!l.isMock,
    ragUsed: false,
    requestSummary: l.requestContent || l.requestSummary || l.summary || '-',
    responseSummary: l.responseContent || l.responseSummary || (l.status === 'success' ? '处理完成' : null) || null,
    errorMessage: l.status === 'success' ? null : (l.error || '调用失败'),
    durationMillis: Math.round((parseFloat(l.duration) || 1.2) * 1000),
    createdAt: l.time || l.createdAt,
  }))),

  // ================================================================
  // Prompt 模板管理
  // ================================================================
  'GET /api/admin/ai-prompts': () => list(mapItems(mockAiPrompts, (p: any) => ({
    id: p.id,
    name: p.name,
    module: (p.module || '').toUpperCase(),
    promptText: p.promptText,
    enabled: !!p.enabled,
    updatedAt: p.updatedAt || now(),
  }))),
  'POST /api/admin/ai-prompts/save': (p) => ({
    id: p.id || Date.now(),
    scene: p.scene,
    enabled: true,
  }),
  'POST /api/admin/ai-prompts/status': (p) => ({
    id: p.id,
    enabled: p.enabled,
  }),

  // ================================================================
  // RAG 知识库
  // ================================================================
  'GET /api/admin/rag-documents': () => list(mapItems(mockDocuments, (d: any) => ({
    id: d.id,
    title: d.name,
    docType: 'MD',
    scene: 'TRIAGE',
    version: 'v1',
    chunkCount: d.chunkStatus === 'completed' ? 12 : 0,
    enabled: !!d.enabled,
    vectorStatus: (d.vectorStatus || 'PENDING').toUpperCase(),
    vectorSyncedAt: d.vectorStatus === 'completed' ? '2026-06-23 12:10' : '',
    errorMessage: d.vectorStatus === 'failed' ? '向量化失败' : '',
  }))),
  'GET /api/admin/rag-documents/{documentId}': (p) => ({
    id: Number(p.documentId),
    title: '呼吸内科知识库',
    originalFileName: 'respiratory.md',
    fileSize: 2048,
    docType: 'MD',
    scene: 'TRIAGE',
    version: 'v1',
    source: '管理端上传',
    keywords: '胸闷,气短',
    chunkCount: 12,
    enabled: true,
    vectorStatus: 'SYNCED',
  }),
  'GET /api/admin/rag-documents/{documentId}/chunks': () => ([{
    chunkId: 1, documentId: 1, chunkIndex: 0,
    startOffset: 0, endOffset: 800,
    keywords: '胸闷,气短',
    content: '切片内容摘要...',
    vectorStatus: 'SYNCED',
    vectorSyncedAt: '2026-06-23 12:10',
    errorMessage: '',
  }]),
  'POST /api/admin/rag-documents/upload': () => ({
    id: Date.now(), title: '新上传文档',
    chunkCount: 0, enabled: true, vectorStatus: 'PENDING',
  }),
  'POST /api/admin/rag-documents/{documentId}/status': (p) => ({
    id: Number(p.documentId), enabled: p.enabled ?? true,
  }),
  'POST /api/admin/rag-documents/{documentId}/resync': (p) => ({
    id: Number(p.documentId),
    vectorStatus: 'SYNCING',
    message: '已触发重新向量化',
  }),

  // ================================================================
  // AI 配置
  // ================================================================
  'GET /api/admin/ai-config': () => ({
    rag: { enabled: true, syncOnStartup: false, topK: 5 },
    llm: { enabled: true, baseUrl: 'https://api.siliconflow.cn/v1', apiKeyMasked: 'sk-***', model: 'Qwen/Qwen2.5-72B-Instruct', timeoutSeconds: 60 },
    embedding: { baseUrl: 'https://api.siliconflow.cn/v1', apiKeyMasked: 'sk-***', model: 'Qwen/Qwen3-Embedding-8B', timeoutSeconds: 60 },
    chroma: { baseUrl: 'http://localhost:8000', collectionName: 'cloudbrain' },
    asr: { baseUrl: 'dashscope.aliyuncs.com', apiKeyMasked: '********', model: 'qwen3-asr-flash-realtime' },
  }),
  'POST /api/admin/ai-config/save': (p) => ({
    ...p,
    llm: { ...p.llm, apiKeyMasked: 'sk-***' },
    embedding: { ...p.embedding, apiKeyMasked: 'sk-***' },
    asr: { ...p.asr, apiKeyMasked: p.asr?.apiKey ? '********' : '' },
  }),

  // ================================================================
  // 规则库
  // ================================================================
  'GET /api/admin/disease-rules': () => list(mapItems(mockDiseaseRules, (r: any) => ({
    id: r.id,
    diseaseName: r.diseaseName,
    aliases: r.keywords,
    departmentName: r.departmentName,
    riskLevel: r.priority <= 1 ? '高风险' : r.priority <= 2 ? '中风险' : '低风险',
    enabled: !!r.enabled,
  }))),
  'POST /api/admin/disease-rule/save': (p) => ({
    id: p.id || Date.now(),
    diseaseName: p.diseaseName,
    enabled: true,
  }),
  'POST /api/admin/disease-rule/status': (p) => ({
    id: p.id,
    enabled: p.enabled,
  }),
  'GET /api/admin/indicator-rules': () => list(mapItems(mockIndicatorRules, (r: any) => ({
    id: r.id,
    resultType: r.itemType === 'exam' ? 'EXAM' : 'LAB',
    itemName: r.indicatorName,
    indicatorName: r.indicatorName,
    riskLevel: '中风险',
    enabled: !!r.enabled,
  }))),
  'POST /api/admin/indicator-rule/save': (p) => ({
    id: p.id || Date.now(),
    resultType: p.resultType,
    enabled: true,
  }),
  'POST /api/admin/indicator-rule/status': (p) => ({
    id: p.id,
    enabled: p.enabled,
  }),

  // ================================================================
  // 通知模板管理
  // ================================================================
  'GET /api/admin/notification-templates': () => list(mapItems(mockNotificationTemplates, (t: any) => ({
    id: t.id,
    messageType: (t.type || '').toUpperCase(),
    receiverType: 'PATIENT',
    sceneName: t.name,
    titleTemplate: t.title,
    contentTemplate: t.content,
    templateEnabled: !!t.enabled,
    websocketEnabled: true,
    sseEnabled: true,
    updatedAt: t.updatedAt,
  }))),
  'GET /api/admin/notification-templates/{id}': (p) => ({
    id: Number(p.id),
    messageType: 'EXAM_RESULT_COMPLETED',
    receiverType: 'PATIENT',
    sceneName: '检查结果完成通知',
    titleTemplate: '检查结果已完成',
    contentTemplate: '${content}',
    templateEnabled: true,
    websocketEnabled: true,
    sseEnabled: true,
    remark: '患者端检查结果提醒',
  }),
  'POST /api/admin/notification-templates/save': (p) => ({
    id: p.id || Date.now(),
    templateEnabled: true,
    websocketEnabled: true,
    sseEnabled: true,
  }),
  'POST /api/admin/notification-templates/status': (p) => ({
    id: p.id,
    templateEnabled: p.templateEnabled ?? true,
    websocketEnabled: p.websocketEnabled ?? true,
    sseEnabled: p.sseEnabled ?? true,
  }),

  // ================================================================
  // 通知审计
  // ================================================================
  'GET /api/admin/notification-audit': () => list(mapItems(mockNotificationAudit, (a: any) => ({
    id: a.id,
    eventId: `NOTIFY-${String(a.id).padStart(3, '0')}`,
    receiverType: a.recipient?.includes('@') ? 'PATIENT' : 'DOCTOR',
    receiverId: a.id, messageType: (a.templateName || '').replace(/\s+/g, '_').toUpperCase(),
    title: a.templateName,
    content: a.templateName + ' 内容',
    read: a.status === 'sent',
    deliveryStatus: a.status === 'failed' ? 'FAILED' : a.status === 'pending' ? 'PENDING' : 'DELIVERED',
    retryCount: a.status === 'failed' ? 2 : 0,
    createdAt: a.sentAt,
  }))),

  // ================================================================
  // 通用通知接口
  // ================================================================
  'GET /api/notifications': () => ([]),
  'POST /api/notifications/{id}/read': () => ({ success: true }),

  // ================================================================
  // EXT-ADEV 设备管理
  // ================================================================
  'GET /api/admin/devices/groups': (p) => ({
    items: mockDeviceGroups.filter((group: any) => !p.kind || group.resourceKind === p.kind),
  }),
  'GET /api/admin/devices/categories': () => ({
    items: mockDeviceCategories.map((c: any) => ({
      categoryId: c.categoryId,
      categoryName: c.categoryName,
      categoryCode: c.categoryCode,
      enabled: c.enabled,
      deviceCount: c.deviceCount,
      remark: c.remark,
    })),
  }),
  'POST /api/admin/devices/category/save': (p) => ({
    categoryId: p.categoryId || Date.now(),
    categoryName: p.categoryName,
    categoryCode: p.categoryCode,
    enabled: p.enabled ?? true,
    updatedAt: now(),
  }),
  'POST /api/admin/devices/category/status': (p) => ({
    categoryId: p.categoryId,
    enabled: p.enabled,
    updatedAt: now(),
  }),
  'GET /api/admin/devices': () => ({
    total: mockDevices.length,
    items: mockDevices.map((d: any) => ({
      deviceId: d.deviceId,
      deviceCode: d.deviceCode,
      deviceName: d.deviceName,
      groupCode: d.groupCode,
      groupName: d.groupName,
      resourceKind: d.resourceKind,
      categoryId: d.categoryId,
      categoryName: d.categoryName,
      departmentId: d.departmentId,
      departmentName: d.departmentName,
      manufacturer: d.manufacturer,
      model: d.model,
      location: d.location,
      status: d.status,
      purchaseDate: d.purchaseDate,
      lastMaintenanceAt: d.lastMaintenanceAt,
      usageCount: d.usageCount,
      maintenanceCount: d.maintenanceCount,
      abnormalCount: d.abnormalCount,
      remark: d.remark || '',
      createdAt: d.createdAt,
      updatedAt: d.updatedAt,
    })),
  }),
  'GET /api/admin/devices/{deviceId}': (p) => {
    const d = mockDevices.find((d: any) => d.deviceId === Number(p.deviceId))
    return d ? {
      deviceId: d.deviceId, deviceCode: d.deviceCode, deviceName: d.deviceName,
      groupCode: d.groupCode, groupName: d.groupName, resourceKind: d.resourceKind,
      categoryId: d.categoryId, categoryName: d.categoryName, departmentId: d.departmentId,
      departmentName: d.departmentName, manufacturer: d.manufacturer, model: d.model,
      location: d.location, status: d.status, purchaseDate: d.purchaseDate,
      lastMaintenanceAt: d.lastMaintenanceAt, usageCount: d.usageCount,
      maintenanceCount: d.maintenanceCount, abnormalCount: d.abnormalCount,
      remark: d.remark || '', createdAt: d.createdAt, updatedAt: d.updatedAt,
    } : null
  },
  'POST /api/admin/devices/save': (p) => ({
    deviceId: p.deviceId || Date.now(),
    deviceCode: p.deviceCode,
    deviceName: p.deviceName,
    groupCode: p.groupCode,
    groupName: mockDeviceGroups.find((group: any) => group.groupCode === p.groupCode)?.groupName || '',
    categoryName: '影像设备',
    departmentName: '影像科',
    status: 'ENABLED',
    updatedAt: now(),
  }),
  'POST /api/admin/devices/status': (p) => ({
    deviceId: p.deviceId,
    status: p.status,
    updatedAt: now(),
  }),
  'POST /api/admin/devices/maintenance/save': (p) => {
    const device = mockDevices.find(d => d.deviceId === p.deviceId)
    const newRecord = {
      recordId: Date.now(),
      deviceId: p.deviceId,
      deviceName: device?.deviceName || p.deviceName || '未知设备',
      type: p.maintenanceType || 'MAINTENANCE',
      description: p.description || '已完成维护',
      handler: p.operatorName || '设备管理员',
      cost: p.cost ?? 0,
      happenedAt: p.maintenanceTime || now(),
      createdAt: now(),
    }
    mockDeviceMaintenanceRecords.unshift(newRecord)
    return {
      recordId: newRecord.recordId,
      deviceId: newRecord.deviceId,
      deviceName: newRecord.deviceName,
      maintenanceType: newRecord.type,
      result: 'completed',
      maintenanceTime: newRecord.happenedAt,
      deviceStatus: device?.status || 'ENABLED',
    }
  },
  'GET /api/admin/devices/maintenance/list': () => ({
    items: mapItems(mockDeviceMaintenanceRecords, (r: any) => ({
      maintenanceId: r.recordId,
      deviceId: r.deviceId,
      deviceName: r.deviceName,
      maintenanceType: r.type,
      description: r.description,
      result: r.result || '',
      operatorName: r.handler,
      cost: r.cost ?? 0,
      maintenanceTime: r.happenedAt,
      nextMaintenanceDate: '',
      remark: '',
      createdAt: r.createdAt || '',
      deviceStatus: 'ENABLED',
    })),
  }),
  'GET /api/admin/devices/usage-records': () => ({
    total: mockDeviceUsageRecords.length,
    items: mockDeviceUsageRecords.map((r: any) => ({
      usageId: r.recordId,
      deviceId: r.deviceId,
      deviceName: r.deviceName,
      examOrderNo: r.examOrderNo || 'EXO' + String(r.examOrderId).padStart(10, '0'),
      examOrderId: r.examOrderId,
      patientName: r.patientName,
      doctorName: r.doctorName,
      resultStatus: 'COMPLETED',
      usedAt: r.usedAt,
      duration: r.duration ?? 0,
    })),
  }),
  'GET /api/admin/devices/statistics': () => ({
    totalDevices: 20,
    usageCount: 128,
    maintenanceCount: mockDeviceStatistics.maintenanceCount,
    abnormalCount: mockDeviceStatistics.abnormalCount,
    usageRate: 0.76,
  }),

  // ================================================================
  // EXT-ASCH 排班管理增强
  // ================================================================
  'EXT-ASCH1 GET /api/admin/schedules': () => list(mapItems(mockSchedules, (s: any) => ({
    scheduleId: Number(s.id?.replace('sch-', '')) || s.id,
    doctorId: 1,
    doctorName: s.doctor,
    departmentId: null,
    departmentName: s.dept,
    scheduleDate: s.date,
    timeSlot: s.timeSlot,
    shiftType: s.timeSlot?.startsWith('08') ? 'AM' : 'PM',
    startTime: s.timeSlot?.split('-')[0] + ':00',
    endTime: s.timeSlot?.split('-')[1] + ':00',
    totalQuota: s.maxCount,
    leftQuota: s.maxCount - (s.booked || 0),
    maxVisitCount: s.maxCount,
    leftVisitCount: s.maxCount - (s.booked || 0),
    status: s.maxCount - (s.booked || 0) <= 0 ? 'FULL' : 'OPEN',
    enabled: s.status === 'active',
    slots: [
      { slotId: 101, timeSlot: '08:00:00-08:30:00', slotStartTime: '08:00:00', slotEndTime: '08:30:00', maxVisitCount: 4, leftVisitCount: 3, enabled: true },
      { slotId: 102, timeSlot: '08:30:00-09:00:00', slotStartTime: '08:30:00', slotEndTime: '09:00:00', maxVisitCount: 4, leftVisitCount: 4, enabled: true },
    ],
    updatedAt: null,
  }))),
  'EXT-ASCH2 POST /api/admin/schedule/save': (p) => ({
    scheduleId: p.scheduleId || Date.now(), doctorId: p.doctorId,
    doctorName: '张医生', departmentId: null, departmentName: '呼吸内科',
    scheduleDate: p.scheduleDate, timeSlot: p.timeSlot,
    shiftType: p.shiftType || 'AM', startTime: p.startTime || '08:00:00',
    endTime: p.endTime || '12:00:00', totalQuota: p.totalQuota || 30,
    leftQuota: p.leftQuota || 30, maxVisitCount: p.maxVisitCount || 30,
    leftVisitCount: p.leftVisitCount || 30, status: 'OPEN', enabled: true,
    slots: (p.slots || []).map((s: any, i: number) => ({
      slotId: s.slotId || 101 + i, timeSlot: `${s.slotStartTime}-${s.slotEndTime}`,
      slotStartTime: s.slotStartTime, slotEndTime: s.slotEndTime,
      maxVisitCount: s.maxVisitCount || 4, leftVisitCount: s.leftVisitCount || 4,
      enabled: true,
    })),
    updatedAt: null,
  }),
  'EXT-ASCH3 POST /api/admin/schedule/status': (p) => ({
    scheduleId: p.scheduleId, doctorId: 2, doctorName: '张医生',
    departmentId: null, departmentName: '呼吸内科',
    scheduleDate: '2026-06-24', timeSlot: '08:00-12:00',
    shiftType: 'AM', startTime: '08:00:00', endTime: '12:00:00',
    totalQuota: 30, leftQuota: 28, maxVisitCount: 30, leftVisitCount: 28,
    status: 'OPEN', enabled: false,
    slots: [{ slotId: 101, timeSlot: '08:00:00-08:30:00', slotStartTime: '08:00:00', slotEndTime: '08:30:00', maxVisitCount: 4, leftVisitCount: 3, enabled: false }],
    updatedAt: null,
  }),
  'EXT-ASCH4 POST /api/admin/schedule/ai-generate': (p) => {
    const results = []
    const start = new Date(p.startDate || '2026-06-24')
    for (let i = 0; i < (p.days || 7); i++) {
      const d = new Date(start)
      d.setDate(d.getDate() + i)
      const ds = d.toISOString().slice(0, 10)
      for (const ts of (p.timeSlots || ['08:00-12:00', '14:00-17:00'])) {
        results.push({
          scheduleId: Date.now() + i, doctorId: p.doctorId || 2,
          doctorName: '张医生', departmentId: null, departmentName: '呼吸内科',
          scheduleDate: ds, timeSlot: ts,
          shiftType: ts.startsWith('08') ? 'AM' : 'PM',
          startTime: ts.split('-')[0] + ':00',
          endTime: ts.split('-')[1] + ':00',
          totalQuota: p.totalQuota || 30, leftQuota: p.totalQuota || 30,
          maxVisitCount: p.totalQuota || 30, leftVisitCount: p.totalQuota || 30,
          status: 'OPEN', enabled: true,
          slots: [{ slotId: 101, timeSlot: '08:00:00-08:30:00', slotStartTime: '08:00:00', slotEndTime: '08:30:00', maxVisitCount: 4, leftVisitCount: 4, enabled: true }],
          updatedAt: null,
        })
      }
    }
    return results
  },

  // ================================================================
  // EXT-ASTAT 统计概览
  // ================================================================
  'GET /api/admin/statistics/overview': () => ({
    visitCount: 120, completedVisitCount: 96, prescriptionCount: 80,
    examOrderCount: 30, labOrderCount: 45, pharmacyDispenseCount: 70,
    deviceUsageCount: 28, highRiskCount: 5,
  }),
  'GET /api/admin/statistics/visits/trend': () => ({
    unit: '人次',
    labels: ['2026-06-20', '2026-06-21', '2026-06-22', '2026-06-23', '2026-06-24', '2026-06-25'],
    series: [
      { name: '挂号量', data: [30, 42, 38, 45, 50, 36] },
      { name: '完成门诊量', data: [24, 36, 32, 40, 44, 30] },
    ],
  }),
  'GET /api/admin/statistics/departments': () => ({
    items: (mockDepartmentStats || []).map((d: any, i: number) => ({
      departmentId: i + 1,
      departmentName: d.departmentName,
      visitCount: d.registrationCount || 0,
      completedVisitCount: d.consultationCount || 0,
      prescriptionCount: Math.floor((d.consultationCount || 0) * 0.7),
      examOrderCount: Math.floor((d.consultationCount || 0) * 0.3),
      labOrderCount: Math.floor((d.consultationCount || 0) * 0.5),
    })),
  }),
  'GET /api/admin/statistics/doctors': () => ({
    items: (mockDoctorRankings || []).map((d: any) => ({
      doctorId: 1, doctorName: d.doctorName,
      departmentName: d.departmentName,
      visitCount: d.consultationCount || 0,
      completedVisitCount: Math.floor((d.consultationCount || 0) * (d.completionRate || 0.9)),
      completionRate: d.completionRate || 0.9,
      prescriptionCount: d.prescriptionCount || 0,
      highRiskPrescriptionCount: Math.floor((d.prescriptionCount || 0) * 0.05),
    })),
  }),
  'GET /api/admin/statistics/prescriptions': () => ({
    prescriptionCount: 80, approvedCount: 70, rejectedCount: 3,
    highRiskCount: 5,
    topDrugs: [
      { drugId: 10, drugName: '阿莫西林胶囊', quantity: 120, unit: '盒' },
      { drugId: 5, drugName: '阿托伐他汀', quantity: 88, unit: '盒' },
      { drugId: 7, drugName: '二甲双胍', quantity: 72, unit: '盒' },
    ],
  }),
  'GET /api/admin/statistics/inspection': () => ({
    examOrderCount: 30, examCompletedCount: 24,
    labOrderCount: 45, labCompletedCount: 38,
    abnormalResultCount: 8, completionRate: 0.8267,
  }),
  'GET /api/admin/statistics/pharmacy': () => ({
    dispenseCount: 70, returnCount: 4,
    inventoryWarningCount: 6, nearExpireBatchCount: 3, expiredBatchCount: 1,
  }),
  'GET /api/admin/statistics/devices': () => ({
    totalDevices: 20, usageCount: 128,
    maintenanceCount: 12, abnormalCount: 3, usageRate: 0.76,
  }),

  // ================================================================
  // EXT-ACHART 统计图表
  // ================================================================
  'GET /api/admin/statistics/charts/visit-trend': () => ({
    title: '门诊量趋势', chartType: 'LINE', unit: '人次',
    labels: ['2026-06-20', '2026-06-21', '2026-06-22', '2026-06-23', '2026-06-24', '2026-06-25'],
    series: [{ name: '挂号量', data: [30, 42, 38, 45, 50, 36] }],
  }),
  'GET /api/admin/statistics/charts/department-distribution': () => ({
    title: '科室分布', chartType: 'PIE', unit: '人次',
    labels: ['神经内科', '心血管内科', '呼吸内科', '消化内科', '内分泌科'],
    series: [{ name: '挂号量', data: [42, 36, 28, 24, 20] }],
  }),
  'GET /api/admin/statistics/charts/doctor-ranking': () => ({
    title: '医生接诊排行', chartType: 'BAR', unit: '人次',
    labels: ['张明远', '王建国', '李慧文', '陈晓红', '赵丽华'],
    series: [{ name: '接诊量', data: [32, 28, 24, 22, 18] }],
  }),
  'GET /api/admin/statistics/charts/prescription-risk': () => ({
    title: '处方风险分布', chartType: 'PIE', unit: '张',
    labels: ['低风险', '中风险', '高风险'],
    series: [{ name: '处方数量', data: [60, 15, 5] }],
  }),
  'GET /api/admin/statistics/charts/device-usage': () => ({
    title: '设备使用量', chartType: 'BAR', unit: '次',
    labels: ['胸部 CT', 'GE Signa MRI', '罗氏生化分析仪', '飞利浦超声', '迈瑞监护'],
    series: [{ name: '使用次数', data: [128, 96, 85, 72, 56] }],
  }),

  // ================================================================
  // EXT-ARBAC RBAC 权限管理
  // ================================================================
  'GET /api/admin/rbac/roles': () => ({
    items: mapItems(mockRbacRoles, (r: any) => ({
      roleId: r.roleId,
      roleCode: r.roleCode,
      roleName: r.roleName,
      enabled: !!r.enabled,
      menus: ['dashboard', 'users'],
      permissions: ['admin:user:list'],
      updatedAt: '2026-06-24T12:00:00',
    })),
  }),
  'POST /api/admin/rbac/role/save': (p) => ({
    roleId: p.roleId || Date.now(),
    roleCode: p.roleCode,
    roleName: p.roleName,
    enabled: true,
    updatedAt: now(),
  }),
  'POST /api/admin/rbac/role/status': (p) => ({
    roleId: p.roleId,
    enabled: p.enabled,
    updatedAt: now(),
  }),
  'GET /api/admin/rbac/menus': () => ({
    items: (function flatten(menus: any[]): any[] {
      const result: any[] = []
      function walk(list: any[], parent: number | null) {
        for (const m of list) {
          result.push({
            menuId: m.menuId,
            parentId: m.parentId ?? parent,
            menuCode: m.menuCode || '',
            menuName: m.menuName,
            path: m.path,
            component: m.component || '',
            icon: m.icon || '',
            sortOrder: m.sortOrder ?? 0,
            enabled: !!m.enabled,
            children: [],
          })
          if (m.children) walk(m.children, m.menuId)
        }
      }
      walk(menus, null)
      return result
    })(mockRbacMenus),
  }),
  'POST /api/admin/rbac/menu/save': (p) => ({
    menuId: p.menuId || Date.now(),
    menuCode: p.menuCode,
    menuName: p.menuName,
    enabled: true,
    updatedAt: now(),
  }),
  'POST /api/admin/rbac/menu/status': (p) => ({
    menuId: p.menuId,
    enabled: p.enabled,
    updatedAt: now(),
  }),
  'GET /api/admin/rbac/permissions': () => ({
    items: mapItems(mockRbacPermissions, (p: any) => ({
      permissionId: p.permissionId,
      permissionCode: p.permissionCode,
      permissionName: p.permissionName,
      apiPattern: p.path,
      method: p.method,
      enabled: !!p.enabled,
    })),
  }),
  'POST /api/admin/rbac/permission/save': (p) => ({
    permissionId: p.permissionId || Date.now(),
    permissionCode: p.permissionCode,
    permissionName: p.permissionName,
    enabled: true,
    updatedAt: now(),
  }),
  'POST /api/admin/rbac/permission/status': (p) => ({
    permissionId: p.permissionId,
    enabled: p.enabled,
    updatedAt: now(),
  }),
  'POST /api/admin/rbac/role/assign-menus': (p) => ({
    roleId: p.roleId,
    menuIds: p.menuIds,
    updatedAt: now(),
  }),
  'POST /api/admin/rbac/role/assign-permissions': (p) => ({
    roleId: p.roleId,
    permissionIds: p.permissionIds,
    updatedAt: now(),
  }),
  'POST /api/admin/rbac/account/assign-roles': (p) => ({
    accountType: p.accountType,
    accountId: p.accountId,
    roleIds: p.roleIds,
    updatedAt: now(),
  }),
}

export function getMockHandler(method: string, path: string): Handler | undefined {
  const [pathname, query = ''] = path.split('?', 2)
  const queryParams = Object.fromEntries(new URLSearchParams(query))
  // 精确匹配
  const key = `${method} ${pathname}`
  if (handlers[key]) return (body: any) => handlers[key]({ ...queryParams, ...body })

  // 带路径参数匹配
  for (const [pattern, handler] of Object.entries(handlers)) {
    const regex = new RegExp('^' + pattern.replace(/\{[\w]+\}/g, '([^/]+)') + '$')
    const match = key.match(regex)
    if (match) {
      const paramNames = [...pattern.matchAll(/\{([\w]+)\}/g)].map(m => m[1])
      const paramValues = match.slice(1)
      const params: Record<string, string> = {}
      paramNames.forEach((name, i) => { params[name] = paramValues[i] })
      return (body: any) => handler({ ...queryParams, ...body, ...params })
    }
  }

  return undefined
}
