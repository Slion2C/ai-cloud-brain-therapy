import { describe, expect, it, beforeEach, afterEach, vi } from 'vitest'
import type { QueuePatient } from '@/types'
import type { CopilotSession } from '@/types/consultationCopilot'

const mocks = vi.hoisted(() => ({
  createSession: vi.fn(),
  appendSegment: vi.fn(),
  updateSegment: vi.fn(),
  generateDraft: vi.fn(),
  confirmDraft: vi.fn(),
  acknowledgeAlert: vi.fn(),
  getDoctorInfo: vi.fn(() => ({ doctorAccountId: 7, username: 'doctor007' })),
  getDoctorToken: vi.fn(() => 'doctor-token'),
}))

vi.mock('@/api/client', () => ({
  createCopilotSession: mocks.createSession,
  appendCopilotSegment: mocks.appendSegment,
  updateCopilotSegment: mocks.updateSegment,
  generateCopilotDraft: mocks.generateDraft,
  confirmCopilotDraft: mocks.confirmDraft,
  acknowledgeCopilotAlert: mocks.acknowledgeAlert,
  getDoctorInfo: mocks.getDoctorInfo,
  getDoctorToken: mocks.getDoctorToken,
  fetchAsrConfig: vi.fn(),
}))

function patient(overrides: Partial<QueuePatient> = {}): QueuePatient {
  return {
    registrationId: 100,
    patientId: 100,
    patientName: '测试患者',
    age: 42,
    gender: '男',
    chiefComplaint: '头晕 3 天',
    riskLevel: '中风险',
    queueNo: 'A100',
    status: 'PENDING',
    statusText: '待就诊',
    triageId: 100,
    ...overrides,
  }
}

function remoteSession(p: QueuePatient, overrides: Partial<CopilotSession> = {}): CopilotSession {
  return {
    id: `copilot-${p.registrationId}`,
    registrationId: p.registrationId,
    patientId: p.patientId,
    version: 0,
    status: 'ACTIVE',
    transcript: [],
    draft: null,
    alerts: [],
    actions: [],
    context: {
      allergies: '未登记',
      pastHistory: '未登记',
      currentMedication: '未登记',
      timeline: [],
      resultSummaries: [],
    },
    updatedAt: new Date().toISOString(),
    ...overrides,
  }
}

const flush = async () => { for (let turn = 0; turn < 4; turn += 1) await Promise.resolve() }

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason: unknown) => void
  const promise = new Promise<T>((resolvePromise, rejectPromise) => { resolve = resolvePromise; reject = rejectPromise })
  return { promise, resolve, reject }
}

describe('useConsultationCopilot', () => {
  beforeEach(() => {
    vi.resetModules()
    localStorage.clear()
    mocks.createSession.mockReset()
    mocks.appendSegment.mockReset()
    mocks.updateSegment.mockReset()
    mocks.generateDraft.mockReset()
    mocks.confirmDraft.mockReset()
    mocks.acknowledgeAlert.mockReset()
    mocks.getDoctorInfo.mockReturnValue({ doctorAccountId: 7, username: 'doctor007' })
    mocks.getDoctorToken.mockReturnValue('doctor-token')
    mocks.createSession.mockImplementation(({ registrationId, patientId }) => Promise.resolve(remoteSession(patient({ registrationId, patientId }))))
    mocks.appendSegment.mockImplementation(({ sessionId, segment }) => Promise.resolve({ id: `${sessionId}-segment-1`, ...segment }))
    mocks.updateSegment.mockImplementation(({ segmentId, segment }) => Promise.resolve({ id: segmentId, ...segment }))
    mocks.generateDraft.mockImplementation(({ sessionId, expectedVersion, sections }) => Promise.resolve({
      id: `${sessionId}-draft-1`,
      version: expectedVersion,
      status: 'GENERATED',
      sections: {
        chiefComplaint: sections?.chiefComplaint || '头晕 3 天',
        presentHistory: sections?.presentHistory || '间断头晕，无明显诱因。',
        pastHistory: sections?.pastHistory || '',
        physicalExam: sections?.physicalExam || '',
        diagnosis: sections?.diagnosis || '头晕待查',
        treatmentAdvice: sections?.treatmentAdvice || '完善相关检查，门诊随访。',
      },
      missingFields: [],
      sourceRefs: ['本次问诊转写'],
      generatedAt: new Date().toISOString(),
      modelUsed: true,
      mockUsed: false,
    }))
    mocks.confirmDraft.mockImplementation(({ sessionId, expectedVersion, sections }) => Promise.resolve({
      id: `${sessionId}-draft-1`,
      version: expectedVersion,
      status: 'CONFIRMED',
      sections,
      missingFields: [],
      sourceRefs: ['本次问诊转写'],
      generatedAt: new Date().toISOString(),
      modelUsed: true,
      mockUsed: false,
    }))
  })

  afterEach(() => localStorage.clear())

  it('restores server sessions independently by registrationId', async () => {
    const { useConsultationCopilot } = await import('@/composables/useConsultationCopilot')
    const copilot = useConsultationCopilot()
    const first = copilot.ensureSession(patient({ patientId: 201, registrationId: 201 }))
    const second = copilot.ensureSession(patient({ patientId: 202, registrationId: 202 }))
    await flush()

    expect(first.id).toBe('copilot-201')
    expect(second.id).toBe('copilot-202')
    expect(first.registrationId).not.toBe(second.registrationId)
    expect(mocks.createSession).toHaveBeenCalledTimes(2)
  })

  it('shares one in-flight request across composable instances and refreshes again after success', async () => {
    const pending = deferred<CopilotSession>()
    mocks.createSession.mockReturnValueOnce(pending.promise)
    const { useConsultationCopilot } = await import('@/composables/useConsultationCopilot')
    const copilot = useConsultationCopilot()
    const p = patient()
    const first = copilot.ensureSession(p)
    const second = useConsultationCopilot().ensureSession(p)
    expect(second).toBe(first)
    expect(mocks.createSession).toHaveBeenCalledTimes(1)

    pending.resolve(remoteSession(p))
    await flush()
    mocks.createSession.mockResolvedValueOnce(remoteSession(p, { version: 3 }))
    expect(copilot.ensureSession(p)).toBe(first)
    await flush()
    expect(mocks.createSession).toHaveBeenCalledTimes(2)
    expect(first.version).toBe(3)
  })

  it('releases a failed request so the same session can retry', async () => {
    mocks.createSession.mockRejectedValueOnce(new Error('会话暂不可用'))
    const { useConsultationCopilot } = await import('@/composables/useConsultationCopilot')
    const copilot = useConsultationCopilot()
    const p = patient()
    const session = copilot.ensureSession(p)
    copilot.ensureSession(p)
    await flush()
    expect(mocks.createSession).toHaveBeenCalledTimes(1)
    expect(copilot.error.value).toBe('会话暂不可用')

    copilot.ensureSession(p)
    await flush()
    expect(mocks.createSession).toHaveBeenCalledTimes(2)
    expect(session.id).toBe('copilot-100')
    expect(copilot.error.value).toBe('')
  })

  it('does not merge or persist a late response after switching doctors', async () => {
    const pending = deferred<CopilotSession>()
    mocks.createSession.mockReturnValueOnce(pending.promise)
    const { useConsultationCopilot } = await import('@/composables/useConsultationCopilot')
    const copilot = useConsultationCopilot()
    const p = patient()
    const first = copilot.ensureSession(p)
    mocks.getDoctorInfo.mockReturnValue({ doctorAccountId: 8, username: 'doctor008' })
    mocks.createSession.mockResolvedValueOnce(remoteSession(p, { id: 'doctor8-session' }))
    const second = copilot.ensureSession(p)
    await flush()
    pending.resolve(remoteSession(p, { id: 'doctor7-session' }))
    await flush()

    expect(mocks.createSession).toHaveBeenCalledTimes(2)
    expect(second).not.toBe(first)
    expect(copilot.sessions[100]?.id).toBe('doctor8-session')
    expect(first.id).toBe('pending-100')
    expect(localStorage.getItem('doctor-copilot-session:v2:7:100')).toBeNull()
    expect(JSON.parse(localStorage.getItem('doctor-copilot-session:v2:8:100') || '{}').session.id).toBe('doctor8-session')
  })

  it('discards a late response when the registration is now bound to a different patient', async () => {
    const pending = deferred<CopilotSession>()
    mocks.createSession.mockReturnValueOnce(pending.promise)
    const { useConsultationCopilot } = await import('@/composables/useConsultationCopilot')
    const copilot = useConsultationCopilot()
    const firstPatient = patient({ patientId: 100 })
    const nextPatient = patient({ patientId: 200 })
    const first = copilot.ensureSession(firstPatient)
    const second = copilot.ensureSession(nextPatient)
    await flush()
    pending.resolve(remoteSession(firstPatient))
    await flush()

    expect(mocks.createSession).toHaveBeenCalledTimes(2)
    expect(second).not.toBe(first)
    expect(copilot.sessions[100]?.patientId).toBe(200)
    expect(first.id).toBe('pending-100')
    expect(JSON.parse(localStorage.getItem('doctor-copilot-session:v2:7:100') || '{}').session.patientId).toBe(200)
  })

  it('rejects mismatched remote patient data before it enters the local session or cache', async () => {
    mocks.createSession.mockResolvedValueOnce(remoteSession(patient(), { patientId: 999 }))
    const { useConsultationCopilot } = await import('@/composables/useConsultationCopilot')
    const copilot = useConsultationCopilot()
    const session = copilot.ensureSession(patient())
    await flush()

    expect(session.patientId).toBe(100)
    expect(session.id).toBe('pending-100')
    expect(copilot.error.value).toContain('不匹配')
    expect(localStorage.getItem('doctor-copilot-session:v2:7:100')).toBeNull()
  })

  it('does not restore a cleared session from a request that finishes later', async () => {
    const pending = deferred<CopilotSession>()
    mocks.createSession.mockReturnValueOnce(pending.promise)
    const { useConsultationCopilot } = await import('@/composables/useConsultationCopilot')
    const copilot = useConsultationCopilot()
    copilot.ensureSession(patient())
    copilot.clearPersistedSession(100)
    pending.resolve(remoteSession(patient()))
    await flush()

    expect(copilot.sessions[100]).toBeUndefined()
    expect(localStorage.getItem('doctor-copilot-session:v2:7:100')).toBeNull()
  })

  it('generates and confirms a server draft, while retaining failure as a failed state', async () => {
    const { useConsultationCopilot } = await import('@/composables/useConsultationCopilot')
    const copilot = useConsultationCopilot()
    const session = copilot.ensureSession(patient({ registrationId: 210 }))
    await flush()

    const draft = await copilot.generateDraft(210)
    expect(draft?.status).toBe('GENERATED')
    expect(draft?.modelUsed).toBe(true)
    expect(session.draft?.sections.diagnosis).toBe('头晕待查')
    expect(await copilot.confirmDraft(210)).toBe(true)
    expect(session.draft?.status).toBe('CONFIRMED')

    mocks.generateDraft.mockRejectedValueOnce(new Error('AI 服务超时'))
    const failed = await copilot.generateDraft(210)
    expect(failed).toBeNull()
    expect(copilot.error.value).toContain('AI 服务超时')
    expect(session.draft?.status).toBe('CONFIRMED')
  })

  it('supports a completely manual draft and blocks unacknowledged critical alerts', async () => {
    const { useConsultationCopilot } = await import('@/composables/useConsultationCopilot')
    const copilot = useConsultationCopilot()
    const session = copilot.ensureSession(patient({ registrationId: 220 }))
    await flush()
    session.alerts.push({ id: 'critical-220', severity: 'CRITICAL', kind: 'ALLERGY', message: '青霉素过敏', sourceRefs: ['患者档案'], acknowledged: false })

    copilot.startManualDraft(220)
    expect(copilot.complete(220)).toEqual({ ok: false, reason: '请先确认或处理全部高风险提醒' })
    copilot.updateDraftSection(220, 'chiefComplaint', '头晕')
    copilot.updateDraftSection(220, 'presentHistory', '反复头晕 3 天')
    copilot.updateDraftSection(220, 'diagnosis', '头晕待查')
    copilot.updateDraftSection(220, 'treatmentAdvice', '完善检查')
    expect(await copilot.confirmDraft(220)).toBe(true)

    mocks.acknowledgeAlert.mockImplementation(({ alertId }) => Promise.resolve({
      ...session,
      version: session.version + 1,
      alerts: session.alerts.map(alert => alert.id === alertId ? { ...alert, acknowledged: true } : alert),
    }))
    await copilot.acknowledgeAlert(220, 'critical-220')
    expect(copilot.complete(220)).toEqual({ ok: true })
  })

  it('flips one transcript segment at a time and persists ASR segments', async () => {
    const { useConsultationCopilot } = await import('@/composables/useConsultationCopilot')
    const copilot = useConsultationCopilot()
    const session = copilot.ensureSession(patient({ registrationId: 230 }))
    await flush()
    copilot.addSegment(session.id, 230, { speaker: 'UNKNOWN', source: 'ASR', text: '待确认的录音片段' })
    await flush()
    const segment = session.transcript[0]
    expect(segment?.id).toBe('copilot-230-segment-1')
    expect(copilot.flipSegmentRole(230, session.id, segment!.id)).toBe('DOCTOR')
    expect(session.transcript[0]?.speaker).toBe('DOCTOR')
    expect(copilot.flipSegmentRole(230, session.id, segment!.id)).toBe('PATIENT')
    expect(session.transcript[0]?.speaker).toBe('PATIENT')
    expect(session.transcript[0]?.edited).toBe(true)
    expect(mocks.appendSegment).toHaveBeenCalledWith(expect.objectContaining({ expectedVersion: 0 }))
  })

  it('falls back to text when microphone access is unavailable', async () => {
    const { useConsultationCopilot } = await import('@/composables/useConsultationCopilot')
    const copilot = useConsultationCopilot()
    const session = copilot.ensureSession(patient({ registrationId: 240 }))
    await flush()
    await copilot.toggleVoice(240, session.id)
    expect(copilot.voiceRecording.value).toBe(false)
    expect(copilot.voiceError.value).toContain('回退文字录入')
  })
})
