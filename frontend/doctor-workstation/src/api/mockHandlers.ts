/**
 * 医生工作站 Mock 处理器注册表
 * 已覆盖 doctor-api.md 全部 30+ 端点
 */
import { config } from '@/config'
import { trainingMockHandlers } from './trainingMock'

type MockHandler = (params?: any, path?: string, query?: URLSearchParams) => any

function delay(ms: number) {
  return new Promise(r => setTimeout(r, ms))
}

// 共享状态
let notificationIdCounter = 0
/** Demo critical value; the threshold text is illustrative, real ones come from the lab department's rules. */
const mockCriticalValues = [
  { id: 1, labResultId: 3, labOrderId: 3, patientId: 1, patientName: '王小明', itemName: '血常规', indicatorName: '血钾', value: '6.8', unit: 'mmol/L',
    direction: 'HIGH', threshold: '≥6.5', status: 'OPEN', createdAt: new Date().toISOString(), ackedAt: null as string | null, ackNote: null as string | null },
]

/**
 * 调试日志
 */
const handlers: Record<string, MockHandler> = {
  // ===== 通用接口 =====

  'POST /api/doctor/login': async (params: { username: string; password: string }) => {
    await delay(500)
    return {
      data: {
          token: 'mock-doctor-token-' + Date.now(),
          doctor: {
            id: 1,
            doctorAccountId: 1,
          username: params?.username || 'doctor001',
          name: '张明远',
          roleId: 'doctor',
          roleName: '门诊医生',
          departmentName: '神经内科',
          title: '主任医师',
            linkedDoctorId: 1,
          enabled: true,
        },
      },
    }
  },

  'GET /api/doctor/workbench': async (params?: { roleId?: string }) => {
    await delay(300)
    return {
      data: {
        stats: {
          pendingCount: 8,
          completedCount: 3,
          highRiskCount: 1,
          pendingPrescriptionReviewCount: 2,
        },
        recentPatients: [
          { registrationId: 1, patientName: '王小明', age: 22, gender: '男', riskLevel: '中风险', chiefComplaint: '胸闷气短 2 天', status: 'PENDING' },
          { registrationId: 2, patientName: '李秀英', age: 52, gender: '女', riskLevel: '低风险', chiefComplaint: '右侧肢体麻木 3 天', status: 'PENDING' },
          { registrationId: 3, patientName: '陈志强', age: 43, gender: '男', riskLevel: '中风险', chiefComplaint: '反复头晕 1 周', status: 'IN_PROGRESS' },
          { registrationId: 4, patientName: '赵丽华', age: 35, gender: '女', riskLevel: '低风险', chiefComplaint: '睡眠障碍 2 月', status: 'COMPLETED' },
        ],
        tasks: [],
      },
    }
  },

  'GET /api/doctor/today-statistics': async () => {
    await delay(200)
    return {
      data: {
        pendingCount: 8,
        inProgressCount: 2,
        completedCount: 3,
        highRiskCount: 1,
      },
    }
  },

  'GET /api/doctor/my-schedule': async () => {
    await delay(200)
    return {
      data: [
        {
          scheduleId: 1,
          scheduleDate: new Date().toISOString().slice(0, 10),
          timeSlot: '08:00-12:00',
          shiftType: 'AM',
          startTime: '08:00',
          endTime: '12:00',
          totalQuota: 30,
          leftQuota: 12,
          status: 'OPEN',
        },
      ],
    }
  },

  // ===== 门诊医生 =====

  'GET /api/registration/doctor/list': async () => {
    await delay(300)
    return {
      data: [
        { registrationId: 1, patientId: 1, patientName: '王小明', age: 22, gender: '男', chiefComplaint: '胸闷气短 2 天', riskLevel: '中风险', queueNo: 'A001', status: 'PENDING', statusText: '待就诊', triageId: 1 },
        { registrationId: 2, patientId: 2, patientName: '李秀英', age: 52, gender: '女', chiefComplaint: '右侧肢体麻木 3 天', riskLevel: '低风险', queueNo: 'A002', status: 'PENDING', statusText: '待就诊', triageId: 2 },
        { registrationId: 3, patientId: 3, patientName: '陈志强', age: 43, gender: '男', chiefComplaint: '反复头晕 1 周', riskLevel: '中风险', queueNo: 'A003', status: 'IN_PROGRESS', statusText: '就诊中', triageId: 3 },
        { registrationId: 4, patientId: 4, patientName: '赵丽华', age: 35, gender: '女', chiefComplaint: '睡眠障碍 2 月', riskLevel: '低风险', queueNo: 'A004', status: 'COMPLETED', statusText: '已完成', triageId: 4 },
        { registrationId: 5, patientId: 5, patientName: '王建国', age: 67, gender: '男', chiefComplaint: '突发性头痛伴呕吐 2 小时', riskLevel: '高风险', queueNo: 'A005', status: 'PENDING', statusText: '待就诊', triageId: 5 },
      ],
    }
  },

  'GET /api/registration/doctor/history': async () => {
    await delay(300)
    return {
      data: [
        { registrationId: 4, patientId: 4, patientName: '赵丽华', age: 35, gender: '女', chiefComplaint: '睡眠障碍 2 月', riskLevel: '低风险', queueNo: 'A004', status: 'COMPLETED', statusText: '已完成', triageId: 4 },
      ],
    }
  },

  'GET /api/registration/doctor/detail/*': async (params?: { registrationId?: number }) => {
    await delay(300)
    const regId = params?.registrationId || 1
    return {
      data: {
        patient: {
          patientId: regId,
          name: '王小明',
          age: 22,
          gender: '男',
          phone: '138****5678',
          allergyHistory: '青霉素过敏',
          pastHistory: '无重大既往史',
          currentMedication: '无',
        },
        registration: {
          registrationId: regId,
          registrationNo: 'REG202606230001D01',
          departmentName: '神经内科',
          doctorName: '张明远',
          queueNo: 'A001',
          status: 'IN_PROGRESS',
          statusText: '就诊中',
          visitDate: '2026-06-23',
          visitTime: '09:30',
        },
        triageResult: {
          triageId: 1,
          riskLevel: '中风险',
          recommendedDepartment: '神经内科',
          basis: '胸闷气短',
        },
        visitActions: {
          canStartConsultation: true,
          canCreateExamOrder: true,
          canCreateLabOrder: true,
          canCreatePrescription: true,
          canConfirmVisit: true,
          readonly: false,
          currentMedicalRecordId: null,
          currentPrescriptionId: null,
        },
        medicalRecords: [
          { recordId: 1, registrationId: regId, chiefComplaint: '胸闷气短', diagnosis: '胸闷待查', doctorName: '张明远', departmentName: '神经内科', visitTime: '2026-06-23 10:00' },
        ],
        prescriptions: [
          { prescriptionId: 1, prescriptionNo: 'RX202606230001', diagnosis: '胸闷待查', status: 'PENDING_DISPENSE', statusText: '待发药', items: [] },
        ],
      },
    }
  },

  'POST /api/consultation/save': async (params: any) => {
    await delay(300)
    return { data: { consultationId: Date.now(), registrationId: params?.registrationId || 1, registrationStatus: 'IN_PROGRESS' } }
  },

  'POST /api/medical-record/generate': async (params: any) => {
    await delay(800)
    return {
      data: {
        consultationId: params?.consultationId || 1,
        chiefComplaint: '胸闷气短 2 天',
        presentIllness: '活动后胸闷，休息后缓解。',
        pastHistory: '无重大既往史',
        physicalExam: '心率 78 次/分，律齐。',
        diagnosis: '胸闷待查',
        treatmentAdvice: '建议完善心电图检查，规律作息。',
        modelUsed: false,
        mockUsed: true,
        evidenceSummary: {
          gate: 'REVIEW_REQUIRED', evidenceMode: 'MIXED', claimCount: 1,
          supportedClaimCount: 0, validSourceCount: 0, conflict: false,
          reasonCodes: ['SOURCE_TRACE_UNAVAILABLE'], traceId: `medical-record-${params?.consultationId || 1}`,
        },
      },
    }
  },

  'POST /api/medical-record/attribute': async (params: any) => {
    await delay(400)
    const segments = (params?.segments || []) as { seq: number; text: string }[]
    // 启发式：问号 / 医学术语 → 医生；其它交替 → 患者
    const attributions = segments.map((s, i) => {
      const t = (s.text || '').trim()
      let speaker: 'doctor' | 'patient' = 'patient'
      if (/[？?]$/.test(t) || /查体|建议|诊断|开药/.test(t)) speaker = 'doctor'
      else if (i > 0 && segments[i - 1] && /[？?]$/.test((segments[i - 1].text || '').trim())) speaker = 'patient'
      return { seq: s.seq, speaker, confidence: 0.6 }
    })
    return { data: { attributions, modelUsed: false, mockUsed: true } }
  },

  // The code dictionary is imported from the official ICD-10 file; mock mode has none, so searches come back empty.
  'GET /api/medical-record/doctor/diagnosis-codes': async () => ({ data: [] }),

  'POST /api/medical-record/save': async (params: any) => {
    await delay(300)
    return {
      data: {
        recordId: Date.now(),
        registrationId: params?.registrationId || 1,
        patientId: params?.patientId || 1,
        aiGenerated: params?.aiGenerated || false,
        doctorConfirmed: true,
        registrationStatus: 'IN_PROGRESS',
      },
    }
  },

  'GET /api/medical-record/doctor/list': async (params?: { patientId?: number }) => {
    await delay(300)
    return {
      data: [
        { recordId: 1, registrationId: 1, chiefComplaint: '胸闷气短', diagnosis: '胸闷待查', doctorName: '张明远', departmentName: '神经内科', visitTime: '2026-06-23 10:00' },
      ],
    }
  },

  'GET /api/medical-record/doctor/detail/*': async (params?: { recordId?: number }) => {
    await delay(300)
    return {
      data: {
        recordId: params?.recordId || 1,
        registrationId: 1,
        chiefComplaint: '胸闷气短 2 天',
        presentIllness: '活动后胸闷，休息后缓解。',
        pastHistory: '无重大既往史',
        physicalExam: '心率 78 次/分，律齐。',
        diagnosis: '胸闷待查',
        treatmentAdvice: '建议完善心电图检查',
        doctorName: '张明远',
        departmentName: '神经内科',
        aiGenerated: true,
        doctorConfirmed: true,
      },
    }
  },

  'POST /api/prescription/check': async (params: any) => {
    await delay(600)
    const items: any[] = params?.items || []
    const drugNames = items.map((i: any) => (i.drugName || '').toLowerCase()).join(' ')

    // 模拟药物相互作用检测
    const hasHighRisk = drugNames.includes('甘露醇') && (drugNames.includes('氨甲环酸') || drugNames.includes('止血'))
    const hasMediumRisk = drugNames.includes('阿司匹林') && (drugNames.includes('头孢') || drugNames.includes('华法林'))
    const hasAllergyRisk = drugNames.includes('青霉素') || drugNames.includes('阿莫西林')

    const interactions: any[] = []
    const allergyRisks: any[] = []

    if (hasHighRisk) {
      interactions.push({ drugs: '甘露醇注射液 + 氨甲环酸注射液', risk: '中', description: '两者联用可能增加肾脏负担，建议监测肾功能' })
    }
    if (hasMediumRisk) {
      interactions.push({ drugs: '阿司匹林 + ' + (drugNames.includes('头孢') ? '头孢类抗生素' : '华法林'), risk: '低', description: '联合使用需注意出血风险，建议定期检测凝血功能' })
    }
    if (hasAllergyRisk) {
      allergyRisks.push({ drug: drugNames.includes('青霉素') ? '青霉素' : '阿莫西林', risk: '高', description: '患者过敏史不明，建议做皮试或更换为其他抗生素' })
    }

    const hasIssues = interactions.length > 0 || allergyRisks.length > 0
    const riskLevel = hasHighRisk ? '中风险' : hasIssues ? '低风险' : '低风险'
    const reviewResult = hasHighRisk ? '需修改' : hasAllergyRisk ? '需修改' : '审核通过'
    const allowSubmit = !hasHighRisk && !hasAllergyRisk

    return {
      data: {
        riskLevel,
        reviewResult,
        reviewSuggestion: hasIssues
          ? '处方存在 ' + interactions.length + ' 项相互作用、' + allergyRisks.length + ' 项过敏风险，建议调整后重新审核。'
          : '处方整体合理，请结合患者实际情况确认。',
        interactions,
        allergyRisks,
        modelUsed: false,
        mockUsed: true,
        allowSubmit,
        evidenceSummary: {
          gate: hasIssues ? 'REVIEW_REQUIRED' : 'READY_FOR_REVIEW', evidenceMode: 'RULE', claimCount: 1,
          supportedClaimCount: hasIssues ? 0 : 1, validSourceCount: hasIssues ? 0 : 1,
          conflict: false, reasonCodes: hasIssues ? ['KNOWLEDGE_BASE_REVIEW'] : [], traceId: 'mock-rx-trace',
        },
      },
    }
  },

  'POST /api/prescription/create': async (params: any) => {
    await delay(400)
    const items = (params?.items || []).map((item: any, idx: number) => ({
      itemId: idx + 1,
      drugName: item.drugName || '阿司匹林肠溶片',
      specification: item.specification || '100mg*30片',
      dosage: item.dosage || '100mg',
      frequency: item.frequency || '每日 1 次',
      usageMethod: item.usageMethod || '口服',
      quantity: item.quantity || '1',
    }))
    return {
      data: {
        prescriptionId: Date.now(),
        prescriptionNo: 'RX' + Date.now().toString(36).toUpperCase(),
        registrationId: params?.registrationId || 1,
        patientId: params?.patientId || 1,
        diagnosis: params?.diagnosis || '胸闷待查',
        status: 'PENDING_DISPENSE',
        statusText: '待发药',
        items,
      },
    }
  },

  'GET /api/prescription/doctor/detail/*': async (params?: { prescriptionId?: number }) => {
    await delay(300)
    return {
      data: {
        prescriptionId: params?.prescriptionId || 1,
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

  'GET /api/exam-item/list': async () => {
    await delay(300)
    return {
      data: [
        { itemId: 1, itemName: '胸部 CT 平扫', category: '影像检查', price: 260, enabled: true },
        { itemId: 2, itemName: '头颅 CT 平扫', category: '影像检查', price: 240, enabled: true },
        { itemId: 3, itemName: '头颅 MRI 平扫', category: '影像检查', price: 480, enabled: true },
        { itemId: 4, itemName: '腹部 CT 平扫', category: '影像检查', price: 320, enabled: true },
        { itemId: 5, itemName: '胸部 X 线正位', category: '影像检查', price: 80, enabled: true },
        { itemId: 6, itemName: '腹部超声', category: '超声检查', price: 120, enabled: true },
        { itemId: 7, itemName: '心脏彩超', category: '超声检查', price: 320, enabled: true },
        { itemId: 8, itemName: '颈动脉超声', category: '超声检查', price: 180, enabled: true },
        { itemId: 9, itemName: '心电图', category: '功能检查', price: 35, enabled: true },
        { itemId: 10, itemName: '动态心电图', category: '功能检查', price: 260, enabled: true },
        { itemId: 11, itemName: '脑电图', category: '功能检查', price: 120, enabled: true },
        { itemId: 12, itemName: '肺功能检查', category: '功能检查', price: 150, enabled: true },
        { itemId: 13, itemName: '胃镜检查', category: '内镜微创', price: 300, enabled: true },
        { itemId: 14, itemName: '结肠镜检查', category: '内镜微创', price: 380, enabled: true },
        { itemId: 15, itemName: '支气管镜检查', category: '内镜微创', price: 450, enabled: true },
        { itemId: 16, itemName: '腰椎穿刺', category: '专科操作', price: 200, enabled: true },
        { itemId: 17, itemName: '骨髓穿刺', category: '专科操作', price: 260, enabled: true },
        { itemId: 18, itemName: '颈椎 X 线正侧位', category: '影像检查', price: 120, enabled: true },
        { itemId: 19, itemName: '腰椎 X 线正侧位', category: '影像检查', price: 120, enabled: true },
        { itemId: 20, itemName: '骨盆 X 线', category: '影像检查', price: 100, enabled: true },
        { itemId: 21, itemName: '冠脉 CTA', category: '影像检查', price: 980, enabled: true },
        { itemId: 22, itemName: '鼻窦 CT', category: '影像检查', price: 240, enabled: true },
        { itemId: 23, itemName: '颈椎 MRI', category: '影像检查', price: 560, enabled: true },
        { itemId: 24, itemName: '腰椎 MRI', category: '影像检查', price: 560, enabled: true },
        { itemId: 25, itemName: '膝关节 MRI', category: '影像检查', price: 560, enabled: true },
        { itemId: 26, itemName: '甲状腺超声', category: '超声检查', price: 150, enabled: true },
        { itemId: 27, itemName: '乳腺超声', category: '超声检查', price: 160, enabled: true },
        { itemId: 28, itemName: '泌尿系超声', category: '超声检查', price: 140, enabled: true },
        { itemId: 29, itemName: '下肢静脉超声', category: '超声检查', price: 180, enabled: true },
        { itemId: 30, itemName: '肌电图', category: '功能检查', price: 180, enabled: true },
        { itemId: 31, itemName: '骨密度检查', category: '功能检查', price: 120, enabled: true },
        { itemId: 32, itemName: '睡眠呼吸监测', category: '功能检查', price: 320, enabled: true },
        { itemId: 33, itemName: '喉镜检查', category: '内镜微创', price: 180, enabled: true },
        { itemId: 34, itemName: '关节腔穿刺', category: '专科操作', price: 180, enabled: true },
      ],
    }
  },

  'GET /api/lab-item/list': async () => {
    await delay(300)
    return {
      data: [
        { itemId: 1, itemName: '血常规', sampleType: '静脉血', price: 35, enabled: true },
        { itemId: 2, itemName: '凝血四项', sampleType: '静脉血', price: 80, enabled: true },
        { itemId: 3, itemName: '肝功能全套', sampleType: '静脉血', price: 120, enabled: true },
        { itemId: 4, itemName: '肾功能三项', sampleType: '静脉血', price: 60, enabled: true },
        { itemId: 5, itemName: '血糖', sampleType: '静脉血', price: 10, enabled: true },
        { itemId: 6, itemName: '血脂四项', sampleType: '静脉血', price: 80, enabled: true },
        { itemId: 7, itemName: '甲状腺功能五项', sampleType: '静脉血', price: 200, enabled: true },
        { itemId: 8, itemName: '心肌酶谱', sampleType: '静脉血', price: 120, enabled: true },
        { itemId: 9, itemName: '糖化血红蛋白', sampleType: '静脉血', price: 60, enabled: true },
        { itemId: 10, itemName: '尿常规', sampleType: '尿液', price: 20, enabled: true },
        { itemId: 11, itemName: '尿微量白蛋白', sampleType: '尿液', price: 45, enabled: true },
        { itemId: 12, itemName: '便常规+隐血', sampleType: '粪便', price: 30, enabled: true },
        { itemId: 13, itemName: '粪便寄生虫检查', sampleType: '粪便', price: 35, enabled: true },
        { itemId: 14, itemName: '乙肝五项', sampleType: '静脉血', price: 80, enabled: true },
        { itemId: 15, itemName: '丙肝抗体', sampleType: '静脉血', price: 40, enabled: true },
        { itemId: 16, itemName: 'C 反应蛋白', sampleType: '静脉血', price: 35, enabled: true },
        { itemId: 17, itemName: '降钙素原', sampleType: '静脉血', price: 100, enabled: true },
        { itemId: 18, itemName: '尿培养+药敏', sampleType: '微生物/病原', price: 150, enabled: true },
        { itemId: 19, itemName: '痰培养+药敏', sampleType: '微生物/病原', price: 160, enabled: true },
        { itemId: 20, itemName: '血培养', sampleType: '微生物/病原', price: 180, enabled: true },
        { itemId: 21, itemName: '胃幽门螺杆菌检测', sampleType: '其他体液', price: 80, enabled: true },
        { itemId: 22, itemName: '红细胞沉降率', sampleType: '静脉血', price: 20, enabled: true },
        { itemId: 23, itemName: '网织红细胞计数', sampleType: '静脉血', price: 35, enabled: true },
        { itemId: 24, itemName: '血清电解质', sampleType: '静脉血', price: 50, enabled: true },
        { itemId: 25, itemName: '淀粉酶', sampleType: '静脉血', price: 30, enabled: true },
        { itemId: 26, itemName: '脂肪酶', sampleType: '静脉血', price: 35, enabled: true },
        { itemId: 27, itemName: '尿酸', sampleType: '静脉血', price: 15, enabled: true },
        { itemId: 28, itemName: '同型半胱氨酸', sampleType: '静脉血', price: 80, enabled: true },
        { itemId: 29, itemName: '高敏 C 反应蛋白', sampleType: '静脉血', price: 45, enabled: true },
        { itemId: 30, itemName: '甲胎蛋白', sampleType: '静脉血', price: 60, enabled: true },
        { itemId: 31, itemName: '癌胚抗原', sampleType: '静脉血', price: 60, enabled: true },
        { itemId: 32, itemName: '糖类抗原 CA19-9', sampleType: '静脉血', price: 70, enabled: true },
        { itemId: 33, itemName: '前列腺特异抗原', sampleType: '静脉血', price: 80, enabled: true },
        { itemId: 34, itemName: 'HIV 抗体筛查', sampleType: '静脉血', price: 60, enabled: true },
        { itemId: 35, itemName: '梅毒螺旋体抗体', sampleType: '静脉血', price: 45, enabled: true },
        { itemId: 36, itemName: '24 小时尿蛋白定量', sampleType: '尿液', price: 35, enabled: true },
        { itemId: 37, itemName: '尿沉渣镜检', sampleType: '尿液', price: 25, enabled: true },
        { itemId: 38, itemName: '精液常规', sampleType: '其他体液', price: 80, enabled: true },
        { itemId: 39, itemName: '阴道分泌物检查', sampleType: '微生物/病原', price: 55, enabled: true },
        { itemId: 40, itemName: '便培养', sampleType: '微生物/病原', price: 100, enabled: true },
        { itemId: 41, itemName: '组织病理活检', sampleType: '病理', price: 220, enabled: true },
        { itemId: 42, itemName: '幽门螺杆菌 13C 呼气试验', sampleType: '其他体液', price: 120, enabled: true },
        { itemId: 43, itemName: '血清 β-hCG', sampleType: '静脉血', price: 45, enabled: true },
        { itemId: 44, itemName: '流感/呼吸道病毒抗原', sampleType: '鼻咽拭子', price: 80, enabled: true },
        { itemId: 45, itemName: '白介素-6', sampleType: '静脉血', price: 100, enabled: true },
      ],
    }
  },

  'POST /api/exam-order/create': async (params: any) => {
    await delay(400)
    const items = (params?.itemIds || [1]).map((itemId: number, idx: number) => ({
      orderId: Date.now() + idx,
      orderNo: 'EXO' + Date.now().toString(36).toUpperCase(),
      patientId: params?.patientId || 1,
      patientName: '王小明',
      itemId,
      itemName: '检查项目' + itemId,
      clinicalDiagnosis: params?.clinicalDiagnosis || '胸闷待查',
      purpose: params?.purpose || '进一步明确病因',
      status: 'PENDING',
      statusText: '待处理',
      createdAt: new Date().toISOString(),
    }))
    return { data: items }
  },

  'POST /api/lab-order/create': async (params: any) => {
    await delay(400)
    const items = (params?.itemIds || [1]).map((itemId: number, idx: number) => ({
      orderId: Date.now() + idx,
      orderNo: 'LABO' + Date.now().toString(36).toUpperCase(),
      patientId: params?.patientId || 1,
      patientName: '王小明',
      itemId,
      itemName: '检验项目' + itemId,
      sampleType: '静脉血',
      clinicalDiagnosis: params?.clinicalDiagnosis || '胸闷待查',
      purpose: params?.purpose || '进一步明确病因',
      status: 'PENDING',
      statusText: '待处理',
      createdAt: new Date().toISOString(),
    }))
    return { data: items }
  },

  'GET /api/exam-order/doctor/list': async (params?: { patientId?: number; registrationId?: number }) => {
    await delay(300)
    return {
      data: [
        { orderId: 1, orderNo: 'EXO202606230001', registrationId: 1, patientId: 1, itemId: 1, patientName: '王小明', itemName: '胸部 CT', clinicalDiagnosis: '胸闷待查', status: 'PENDING', statusText: '待处理', createdAt: '2026-06-23 10:30' },
        { orderId: 2, orderNo: 'EXO202606230002', registrationId: 1, patientId: 1, itemId: 9, patientName: '王小明', itemName: '心电图', clinicalDiagnosis: '胸闷待查', status: 'COMPLETED', statusText: '已完成', createdAt: '2026-06-23 10:35' },
      ],
    }
  },

  'GET /api/lab-order/doctor/list': async (params?: { patientId?: number; registrationId?: number }) => {
    await delay(300)
    return {
      data: [
        { orderId: 3, orderNo: 'LABO202606230001', registrationId: 1, patientId: 1, itemId: 1, patientName: '王小明', itemName: '血常规', sampleType: '静脉血', clinicalDiagnosis: '胸闷待查', status: 'PENDING', statusText: '待处理', createdAt: '2026-06-23 10:35' },
      ],
    }
  },

  'GET /api/exam-order/doctor/result-list': async (params?: { patientId?: number; registrationId?: number }) => {
    await delay(300)
    return {
      data: [
        { orderId: 2, orderNo: 'EXO202606230002', patientName: '王小明', itemName: '心电图', clinicalDiagnosis: '胸闷待查', status: 'COMPLETED', resultSummary: '心电图未见明显异常', abnormalFlags: '未见明显异常', doctorInterpretation: '建议结合临床症状随访', aiInterpretation: 'AI 辅助解释内容', completedAt: '2026-06-23 11:00' },
      ],
    }
  },

  // Demo critical value; real thresholds are maintained by the lab department in the admin console.
  'GET /api/lab-order/doctor/critical-values': async (_p?: unknown, _path?: string, query?: URLSearchParams) => {
    await delay(200)
    return { data: mockCriticalValues.filter(e => query?.get('status') !== 'OPEN' || e.status === 'OPEN') }
  },
  'POST /api/lab-order/doctor/critical-values/*/ack': async (params?: { note?: string }, path = '') => {
    await delay(200)
    const parts = path.split('/')
    const id = Number(parts[parts.length - 2])
    const e = mockCriticalValues.find(x => x.id === id && x.status === 'OPEN')
    if (!e) throw new Error('危急值不存在、已确认或不属于您的检验申请')
    if (!params?.note?.trim()) throw new Error('请填写处置说明，最多500字')
    Object.assign(e, { status: 'ACKED', ackedAt: new Date().toISOString(), ackNote: params.note.trim() })
    return { data: e }
  },

  'GET /api/lab-order/doctor/result-list': async (params?: { patientId?: number; registrationId?: number }) => {
    await delay(300)
    return {
      data: [
        { orderId: 3, orderNo: 'LABO202606230001', patientName: '王小明', itemName: '血常规', sampleType: '静脉血', clinicalDiagnosis: '胸闷待查', status: 'COMPLETED', resultSummary: '白细胞轻度升高', abnormalFlags: '白细胞偏高', doctorInterpretation: '提示可能存在感染或炎症反应', aiInterpretation: 'AI 辅助解释内容', completedAt: '2026-06-23 11:30' },
      ],
    }
  },

  'POST /api/registration/doctor/complete': async (params: { registrationId: number }) => {
    await delay(400)
    return {
      data: {
        registrationId: params?.registrationId || 1,
        status: 'COMPLETED',
        statusText: '已完成',
        completedAt: new Date().toISOString(),
      },
    }
  },

  'POST /api/ai/function-call': async (params: any) => {
    await delay(600)
    return {
      data: {
        content: '建议优先考虑呼吸内科。',
        toolCallingMode: 'REAL_MODEL_TOOL_CALL',
        toolCallUsed: true,
        toolCalls: [
          { toolName: 'DepartmentDoctorToolService', arguments: {}, resultSummary: '命中呼吸内科医生' },
        ],
        modelUsed: true,
        mockUsed: false,
        errorMessage: '',
      },
    }
  },

  // ===== 检查医生 =====

  'GET /api/exam-order/exam-doctor/list': async (params?: { status?: string; keyword?: string }) => {
    await delay(300)
    return {
      data: [
        { orderId: 1, orderNo: 'EXO202606230001', patientId: 1, patientName: '王小明', itemName: '胸部 CT', departmentName: '呼吸内科', clinicalDiagnosis: '胸闷待查', purpose: '进一步明确病因', status: 'PENDING', statusText: '待检查', createdAt: '2026-06-23 10:30' },
        { orderId: 2, orderNo: 'EXO202606230002', patientId: 2, patientName: '李秀英', itemName: '头颅 MRI', departmentName: '神经内科', clinicalDiagnosis: '右侧肢体麻木', purpose: '进一步明确病因', status: 'COMPLETED', statusText: '已完成', createdAt: '2026-06-23 09:30' },
      ],
    }
  },

  'GET /api/exam-order/exam-doctor/detail/*': async (params?: { orderId?: number }) => {
    await delay(300)
    return {
      data: {
        orderId: params?.orderId || 1,
        orderNo: 'EXO202606230001',
        patientName: '王小明',
        itemName: '胸部 CT',
        departmentName: '呼吸内科',
        applyDoctorName: '张医生',
        clinicalDiagnosis: '胸闷待查',
        purpose: '进一步明确病因',
        remark: '必要时加急',
        status: 'PENDING',
      },
    }
  },

  'POST /api/exam-order/exam-doctor/start': async (params: { orderId: number }) => {
    await delay(300)
    return { data: { orderId: params?.orderId || 1, status: 'PROCESSING', statusText: '检查中' } }
  },

  'POST /api/exam-order/exam-doctor/ai-interpret': async (params: any) => {
    await delay(600)
    const attachmentCount = Array.isArray(params?.attachmentIds) ? params.attachmentIds.length : 0
    const examType = (params?.examType || '').toString().toUpperCase()
    const attachHint = attachmentCount > 0
      ? `已收到医生上传的 ${attachmentCount} 张${examType || ''}影像。`
      : ''
    const bodyByType: Record<string, string> = {
      CT: '所见：脑实质对称，各脑室形态正常，中线结构居中，未见明显异常密度灶。印象：脑内未见明显异常。建议：结合临床症状随访，如有新发神经系统症状及时复查。',
      ECG: '心律：窦性心律，心率约 78 次/分。ST-T 段：未见明显偏移。传导：PR 间期正常，QRS 时限正常。结论：大致正常心电图，建议结合症状动态观察。',
      US: '脏器位置形态正常，内部回声均匀，未见明显占位性病变；血流信号未见异常。结论：所示脏器未见明显异常，建议定期随访。',
      MRI: '序列：T1WI/T2WI/DWI 均已获取。所见：颅内结构对称，脑实质未见异常信号灶。印象：颅内未见明确异常。建议：结合症状定期复查。',
      XRAY: '所见：两肺纹理清晰，肺野透亮度良好，心影不大，膈面光整。印象：两肺及心影未见明显异常。建议：结合临床症状随访。',
    }
    const body = bodyByType[examType] || 'AI 辅助解释：本次检查结果需结合临床症状、既往病史与医生综合判断解读。若出现新发不适或指标持续异常，建议按医嘱进一步随访或专科评估。'
    return { data: { aiInterpretation: attachHint + body, modelUsed: false, mockUsed: true, evidenceSummary: { gate: 'REVIEW_REQUIRED', evidenceMode: 'RAG', claimCount: 1, supportedClaimCount: 0, validSourceCount: 0, conflict: false, reasonCodes: ['NO_RAG_SOURCE'], traceId: 'mock-exam-trace' } } }
  },

  'POST /api/exam-order/exam-doctor/complete': async (params: any) => {
    await delay(400)
    return { data: { orderId: params?.orderId || 1, resultId: Date.now(), status: 'COMPLETED', statusText: '已完成' } }
  },

  // ===== 检验医生 =====

  'GET /api/lab-order/lab-doctor/list': async (params?: { status?: string; keyword?: string }) => {
    await delay(300)
    return {
      data: [
        { orderId: 3, orderNo: 'LABO202606230001', patientId: 1, patientName: '王小明', itemName: '血常规', sampleType: '静脉血', departmentName: '呼吸内科', clinicalDiagnosis: '胸闷待查', purpose: '进一步明确病因', status: 'PENDING', statusText: '待检验', createdAt: '2026-06-23 10:35' },
        { orderId: 4, orderNo: 'LABO202606230002', patientId: 2, patientName: '李秀英', itemName: '凝血功能', sampleType: '静脉血', departmentName: '神经内科', clinicalDiagnosis: '右侧肢体麻木', purpose: '进一步明确病因', status: 'COMPLETED', statusText: '已完成', createdAt: '2026-06-23 09:40' },
      ],
    }
  },

  'GET /api/lab-order/lab-doctor/detail/*': async (params?: { orderId?: number }) => {
    await delay(300)
    return {
      data: {
        orderId: params?.orderId || 3,
        orderNo: 'LABO202606230001',
        patientName: '王小明',
        itemName: '血常规',
        sampleType: '静脉血',
        departmentName: '呼吸内科',
        applyDoctorName: '张医生',
        clinicalDiagnosis: '胸闷待查',
        purpose: '进一步明确病因',
        remark: '必要时加急',
        status: 'PENDING',
      },
    }
  },

  'POST /api/lab-order/lab-doctor/start': async (params: { orderId: number }) => {
    await delay(300)
    return { data: { orderId: params?.orderId || 3, status: 'PROCESSING', statusText: '检验中' } }
  },

  'POST /api/lab-order/lab-doctor/ai-interpret': async (params: any) => {
    await delay(500)
    return { data: { aiInterpretation: 'AI 辅助解释内容：白细胞计数轻度升高，中性粒细胞比例偏高，提示可能存在感染或炎症反应。', modelUsed: false, mockUsed: true, evidenceSummary: { gate: 'REVIEW_REQUIRED', evidenceMode: 'RAG', claimCount: 1, supportedClaimCount: 0, validSourceCount: 0, conflict: false, reasonCodes: ['NO_RAG_SOURCE'], traceId: 'mock-lab-trace' } } }
  },

  'POST /api/lab-order/lab-doctor/complete': async (params: any) => {
    await delay(400)
    return { data: { orderId: params?.orderId || 3, resultId: Date.now(), status: 'COMPLETED', statusText: '已完成' } }
  },

  // ===== 药房 =====

  'GET /api/pharmacy/dispense/list': async (params?: { outpatientNo?: string; prescriptionNo?: string; patientName?: string }) => {
    await delay(300)
    return {
      data: [
        {
          prescriptionId: 1,
          prescriptionNo: 'RX202606230001',
          patientName: '王小明',
          diagnosis: '胸闷待查',
          doctorName: '张明远',
          status: 'PENDING_DISPENSE',
          items: [
            { drugName: '阿司匹林肠溶片', specification: '100mg*30片', quantity: '1', stockEnough: true },
            { drugName: '氯吡格雷 75mg', specification: '75mg*7片', quantity: '1', stockEnough: true },
          ],
        },
        {
          prescriptionId: 2,
          prescriptionNo: 'RX202606230002',
          patientName: '李秀英',
          diagnosis: '右侧肢体麻木',
          doctorName: '张明远',
          status: 'PENDING_DISPENSE',
          items: [
            { drugName: '甲钴胺片', specification: '0.5mg*20片', quantity: '1', stockEnough: true },
          ],
        },
      ],
    }
  },

  'POST /api/pharmacy/dispense/confirm': async (params: { prescriptionId: number; reason?: string }) => {
    await delay(400)
    return { data: { prescriptionId: params?.prescriptionId || 1, status: 'DISPENSED', statusText: '已发药' } }
  },

  'GET /api/pharmacy/return/list': async (params?: { outpatientNo?: string; prescriptionNo?: string; patientName?: string }) => {
    await delay(300)
    return {
      data: [
        { prescriptionId: 3, prescriptionNo: 'RX202606230003', patientName: '陈志强', status: 'DISPENSED', items: [] },
      ],
    }
  },

  'POST /api/prescription/generate': async (params: any) => {
    await delay(600)
    return {
      data: {
        items: [
          { drugName: '阿莫西林胶囊', specification: '0.5g*24粒', dosage: '0.5g', frequency: '每日3次', usageMethod: '口服', quantity: 2, reason: '抗感染治疗' },
        ],
        reasoning: '根据患者症状和诊断，建议抗感染治疗。',
        modelUsed: false,
        mockUsed: true,
      },
    }
  },

  'POST /api/pharmacy/return/confirm': async (params: { prescriptionId: number; reason?: string }) => {
    await delay(400)
    return { data: { prescriptionId: params?.prescriptionId || 3, status: 'RETURNED', statusText: '已退药' } }
  },

  'GET /api/pharmacy/inventory/list': async () => {
    await delay(300)
    return {
      data: [
        { inventoryId: 1, drugName: '阿司匹林肠溶片', specification: '100mg*30片', stockQuantity: 100, warningThreshold: 10, enabled: true, warning: false },
        { inventoryId: 2, drugName: '氯吡格雷 75mg', specification: '75mg*7片', stockQuantity: 5, warningThreshold: 10, enabled: true, warning: true },
        { inventoryId: 3, drugName: '甘露醇注射液', specification: '250ml:50g', stockQuantity: 50, warningThreshold: 10, enabled: true, warning: false },
      ],
    }
  },

  'PUT /api/pharmacy/inventory/update': async (params: any) => {
    await delay(400)
    return {
      data: {
        inventoryId: params?.inventoryId || 1,
        drugName: '阿司匹林肠溶片',
        specification: '100mg*30片',
        stockQuantity: params?.stockQuantity || 100,
        warningThreshold: params?.warningThreshold || 10,
        enabled: true,
      },
    }
  },

  'GET /api/pharmacy/transaction/list': async (params?: { transactionType?: string }) => {
    await delay(300)
    return {
      data: [
        { transactionId: 1, transactionType: 'DISPENSE', prescriptionId: 1, patientName: '王小明', drugName: '阿司匹林肠溶片', specification: '100mg*30片', quantity: 1, beforeStock: 100, afterStock: 99, operatorName: '药房管理员', createdAt: '2026-06-23 12:00' },
        { transactionId: 2, transactionType: 'RETURN', prescriptionId: 3, patientName: '陈志强', drugName: '甲钴胺片', specification: '0.5mg*20片', quantity: 1, beforeStock: 50, afterStock: 51, operatorName: '药房管理员', createdAt: '2026-06-23 13:00' },
        { transactionId: 3, transactionType: 'ADJUST', prescriptionId: 0, patientName: '-', drugName: '氯吡格雷 75mg', specification: '75mg*7片', quantity: 10, beforeStock: 5, afterStock: 15, operatorName: '药房管理员', createdAt: '2026-06-23 14:00' },
      ],
    }
  },

  // ===== 通知 =====

  'GET /api/notifications': async () => {
    await delay(200)
    return {
      data: {
        unreadCount: 2,
        items: [
          { id: 1, eventId: 'evt-001', messageType: 'NOTIFICATION', title: 'AI 分诊提醒', content: '患者王小明分诊为中风险，请优先接诊', read: false, deliveryStatus: 'DELIVERED', createdAt: new Date().toISOString() },
          { id: 2, eventId: 'evt-002', messageType: 'NOTIFICATION', title: '处方审核完成', content: '患者李秀英的处方已通过 AI 审核', read: false, deliveryStatus: 'DELIVERED', createdAt: new Date().toISOString() },
          { id: 3, eventId: 'evt-003', messageType: 'NOTIFICATION', title: '系统通知', content: '今日下午 14:30 有科室例会', read: true, deliveryStatus: 'DELIVERED', createdAt: new Date(Date.now() - 86400000).toISOString() },
        ],
      },
    }
  },

  'POST /api/notifications/*/read': async (params?: any) => {
    await delay(200)
    ++notificationIdCounter
    return { data: { id: params?.id || 1, read: true, unreadCount: Math.max(0, 2 - notificationIdCounter) } }
  },

  'GET /api/doctor/copilot/asr-config': async () => {
    return { data: { baseUrl: 'dashscope.aliyuncs.com', model: 'qwen3-asr-flash-realtime', apiKeyConfigured: false } }
  },

  // ===== 检查附件（Mock）=====
  'POST /api/exam-order/attachments/presign': async (params: any) => {
    await delay(200)
    const attachmentId = Date.now()
    return {
      data: {
        attachmentId,
        uploadUrl: `mock://upload/${attachmentId}`,
        objectKey: `orders/${params?.orderId || 0}/mock/${attachmentId}`,
        bucketName: 'exam-attachments',
        expiryMinutes: 15,
        requiredContentType: params?.mimeType || 'application/octet-stream',
      },
    }
  },
  'POST /api/exam-order/attachments/confirm': async (params: any) => {
    await delay(200)
    return {
      data: {
        id: params?.attachmentId || Date.now(),
        orderId: 1,
        patientId: 1,
        uploadedBy: 1,
        fileType: 'IMAGE',
        originalName: 'mock.png',
        mimeType: 'image/png',
        sizeBytes: 102400,
        status: 'READY',
        description: null,
        createdAt: new Date().toISOString(),
        confirmedAt: new Date().toISOString(),
        downloadUrl: 'mock://download/preview.png',
      },
    }
  },
  'GET /api/exam-order/attachments/list': async () => {
    await delay(150)
    return { data: [] }
  },
  'DELETE /api/exam-order/attachments/*': async () => {
    await delay(100)
    return { data: null }
  },
  ...trainingMockHandlers,
}

export function getMockHandler(method: string, path: string): MockHandler | undefined {
  const [cleanPath, query = ''] = path.split('?')
  const key = `${method} ${cleanPath}`
  const wrapHandler = (m: string, p: string, h: MockHandler) => wrap(m, p, h, new URLSearchParams(query))

  // 精确匹配
  if (handlers[key]) return wrapHandler(method, cleanPath, handlers[key])

  // 路径参数通配匹配
  for (const [hk, h] of Object.entries(handlers)) {
    const [hm, hp] = hk.split(' ')
    if (hm !== method) continue

    // 通配符后缀匹配
    if (hp.endsWith('/*')) {
      const prefix = hp.slice(0, -1)
      if (cleanPath.startsWith(prefix)) {
        return wrapHandler(method, cleanPath, h)
      }
    }

    // /api/notifications/3/read → POST /api/notifications/*/read
    if (hp.includes('/*/')) {
      const hpParts = hp.split('/')
      const cpParts = cleanPath.split('/')
      if (hpParts.length === cpParts.length) {
        let match = true
        for (let i = 0; i < hpParts.length; i++) {
          if (hpParts[i] === '*') continue
          if (hpParts[i] !== cpParts[i]) { match = false; break }
        }
        if (match) return wrapHandler(method, cleanPath, h)
      }
    }
  }

  console.warn(`[Mock] 未注册处理器: ${method} ${cleanPath}`)
  return undefined
}

/** The query string is not part of the match; handlers that need it get it as a third argument. */
function wrap(method: string, path: string, handler: MockHandler, query: URLSearchParams): MockHandler {
  return async (params?: any) => {
    try {
      const result = await handler(params, path, query)
      console.log(`[Mock] ${method} ${path}`, result?.data ?? result)
      return result
    } catch (err) {
      console.error(`[Mock] ❌ ${method} ${path}`, err)
      throw err
    }
  }
}
