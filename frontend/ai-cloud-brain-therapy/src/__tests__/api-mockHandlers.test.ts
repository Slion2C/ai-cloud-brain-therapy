import { describe, it, expect } from 'vitest'

describe('getMockHandler()', () => {
  it('matches exact path for POST /api/patient/login', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('POST', '/api/patient/login')
    expect(handler).toBeDefined()
    if (handler) {
      const result = await handler!({ username: 'test', password: '123456', captchaCode: '123456', captchaToken: 'ct' })
      expect(result.data).toBeDefined()
      expect(result.data.token).toContain('patient-jwt-mock-')
      expect(result.data.patient.name).toBe('王小明')
    }
  })

  it('matches exact path for POST /api/patient/register', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('POST', '/api/patient/register')
    expect(handler).toBeDefined()
    const result = await handler!({ username: 'newuser', name: '测试', phone: '13800138000', privacyConsent: true, sensitiveDataConsent: true, captchaToken: 'mock-token', captchaCode: '123456' })
    expect(result.data.username).toBe('newuser')
    expect(result.data.name).toBe('测试')
  })

  it('rejects registration without explicit privacy consent', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('POST', '/api/patient/register')
    await expect(handler!({ username: 'newuser' })).rejects.toThrow('隐私与敏感个人信息处理说明')
  })

  it('matches exact path for POST /api/auth/captcha/send', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('POST', '/api/auth/captcha/send')
    const result = await handler!({ phone: '13800138000' })
    expect(result.data.captchaToken).toMatch(/^CAPTCHA-/)
    expect(result.data.expiresInSeconds).toBe(300)
    expect(result.data.mockCode).toBe('123456')
  })

  it('matches exact path for POST /api/auth/captcha/verify', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('POST', '/api/auth/captcha/verify')
    const result = await handler!({ captchaToken: 'ct', code: '123456' })
    expect(result.data.verified).toBe(true)
  })

  it('matches exact path for GET /api/department/list', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/department/list')
    const result = await handler!()
    expect(result.data.length).toBeGreaterThanOrEqual(5)
    expect(result.data[0].name).toBe('呼吸内科')
  })

  it('matches exact path for GET /api/patient/info', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/patient/info')
    const result = await handler!()
    expect(result.data.name).toBe('王小明')
    expect(result.data.allergyHistory).toBe('青霉素过敏')
  })

  it('matches exact path for PUT /api/patient/info', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('PUT', '/api/patient/info')
    const result = await handler!({ name: '更新名', phone: '13800000001' })
    expect(result.data.name).toBe('更新名')
    expect(result.data.phone).toBe('13800000001')
  })

  it('matches exact path for GET /api/patient/home/summary', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/patient/home/summary')
    const result = await handler!()
    expect(result.data.patientName).toBe('王小明')
    expect(result.data.pendingRegistrationCount).toBe(1)
    expect(result.data.latestRegistration).toBeDefined()
  })

  it('matches exact path for GET /api/patient/health-trend', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/patient/health-trend')
    const result = await handler!()
    expect(Array.isArray(result.data)).toBe(true)
    expect(result.data[0].metricName).toBe('血压')
  })

  it('returns different records for 30-day and 90-day ranges', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/patient/health-trend')
    const range30 = await handler({ from: '2026-05-25', to: '2026-06-23' })
    const range90 = await handler({ from: '2026-03-26', to: '2026-06-23' })
    expect(range30.data.length).toBeGreaterThan(0)
    expect(range90.data.length).toBeGreaterThan(range30.data.length)
    expect(range90.data.some((item: any) => item.date === '2026-05-10')).toBe(true)
  })

  it('matches exact path for POST /api/ai/consult/chat', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('POST', '/api/ai/consult/chat')
    const result = await handler!({ sessionId: 's1', message: '胸闷' })
    expect(result.data.draftTriageId).toBe(1)
    expect(result.data.recommendedDepartment).toBe('呼吸内科')
    expect(result.data.riskLevel).toBe('中风险')
    expect(result.data.mockUsed).toBe(true)
  })

  it('matches exact path for POST /api/triage/consult', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('POST', '/api/triage/consult')
    const result = await handler!({ draftTriageId: 1 })
    expect(result.data.confirmed).toBe(true)
    expect(result.data.departmentName).toBe('呼吸内科')
  })

  it('matches exact path for GET /api/doctor/list', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/doctor/list')
    const result = await handler!()
    expect(result.data.length).toBe(5)
  })

  it('filters doctors by departmentId', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/doctor/list')
    const result = await handler!({ departmentId: 1 })
    expect(result.data.length).toBe(3)
    result.data.forEach((d: any) => expect(d.departmentId).toBe(1))
  })

  it('matches exact path for GET /api/registration/queue-estimate', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/registration/queue-estimate')
    const result = await handler!({ doctorId: 1, visitDate: '2026-07-04', timeSlot: '08:00-12:00' })
    expect(result.data.queueAheadCount).toBe(3)
    expect(result.data.estimatedWaitMinutes).toBe(30)
  })

  it('matches exact path for POST /api/registration/create', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('POST', '/api/registration/create')
    const result = await handler!({ doctorId: 1, departmentName: '呼吸内科', visitDate: '2026-07-04' })
    expect(result.data.status).toBe('PENDING')
    expect(result.data.queueNo).toBe('A001')
  })

  it('matches exact path for GET /api/registration/list', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/registration/list')
    const result = await handler!()
    expect(result.data.length).toBe(2)
    expect(result.data[0].departmentName).toBe('呼吸内科')
  })

  it('matches exact path for POST /api/registration/cancel', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('POST', '/api/registration/cancel')
    const result = await handler!({ registrationId: 1 })
    expect(result.data.status).toBe('CANCELLED')
  })

  it('matches exact path for GET /api/medical-record/list', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/medical-record/list')
    const result = await handler!()
    expect(result.data.length).toBe(1)
    expect(result.data[0].diagnosis).toBe('胸闷待查')
  })

  it('matches exact path for GET /api/prescription/list', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/prescription/list')
    const result = await handler!()
    expect(result.data.length).toBe(1)
    expect(result.data[0].status).toBe('PENDING_DISPENSE')
  })

  it('matches exact path for GET /api/exam-result/list', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/exam-result/list')
    const result = await handler!()
    expect(result.data.length).toBe(1)
    expect(result.data[0].examItem).toBe('胸部 CT')
  })

  it('matches exact path for GET /api/lab-result/list', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/lab-result/list')
    const result = await handler!()
    expect(result.data.length).toBe(1)
    expect(result.data[0].labItemName).toBe('血常规')
  })

  it('matches exact path for GET /api/health-advice/latest', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/health-advice/latest')
    const result = await handler!()
    expect(result.data.dietAdvice).toBeTruthy()
    expect(result.data.mockUsed).toBe(true)
  })

  it('matches exact path for POST /api/ai/health-advice/generate', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('POST', '/api/ai/health-advice/generate')
    const result = await handler!({ focus: '饮食' })
    expect(result.data.dietAdvice).toBeTruthy()
    expect(result.data.exerciseAdvice).toBeTruthy()
  })

  it('matches exact path for GET /api/notifications', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/notifications')
    const result = await handler!()
    expect(result.data.unreadCount).toBe(2)
    expect(result.data.messages.length).toBe(5)
  })

  it('matches wildcard path for GET /api/doctor/5', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/doctor/5')
    expect(handler).toBeDefined()
  })

  it('matches wildcard path for GET /api/triage/result/1', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/triage/result/1')
    expect(handler).toBeDefined()
    const result = await handler!()
    expect(result.data.riskLevel).toBe('中风险')
  })

  it('matches wildcard path for GET /api/registration/detail/1', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/registration/detail/1')
    const result = await handler!()
    expect(result.data.status).toBe('PENDING')
    expect(result.data.clinicRoom).toBeTruthy()
  })

  it('matches wildcard path for GET /api/medical-record/detail/1', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/medical-record/detail/1')
    const result = await handler!()
    expect(result.data.diagnosis).toBe('胸闷待查')
    expect(result.data.aiGenerated).toBe(true)
  })

  it('matches wildcard path for GET /api/prescription/detail/1', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/prescription/detail/1')
    const result = await handler!()
    expect(result.data.items.length).toBeGreaterThanOrEqual(2)
  })

  it('matches wildcard path for GET /api/exam-result/detail/1', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/exam-result/detail/1')
    const result = await handler!()
    expect(result.data.examItem).toBe('胸部 CT')
  })

  it('prefers the specific lesion-view wildcard over the generic exam detail wildcard', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/exam-result/detail/1/lesion-view')
    expect(handler).toBeDefined()
    const result = await handler!()
    expect(result.data.status).toBe('READY')
    expect(result.data.lesions[0].positionLabel).toBe('左肺上叶')
  })

  it('matches wildcard path for GET /api/lab-result/detail/1', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/lab-result/detail/1')
    const result = await handler!()
    expect(result.data.labItemName).toBe('血常规')
  })

  it('matches wildcard path for POST /api/notifications/1/read', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('POST', '/api/notifications/1/read')
    const result = await handler!()
    expect(result.data.read).toBe(true)
    expect(result.data.unreadCount).toBe(1)
  })

  it('returns undefined for unknown path', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('DELETE', '/api/unknown/path')
    expect(handler).toBeUndefined()
  })

  it('returns undefined for unknown method on known path', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('DELETE', '/api/patient/info')
    expect(handler).toBeUndefined()
  })

  it('handles query strings by stripping them', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/doctor/list?departmentId=1')
    expect(handler).toBeDefined()
  })

  it('handles query strings on wildcard paths', async () => {
    const { getMockHandler } = await import('@/api/mockHandlers')
    const handler = getMockHandler('GET', '/api/registration/detail/1?foo=bar')
    expect(handler).toBeDefined()
  })
})
