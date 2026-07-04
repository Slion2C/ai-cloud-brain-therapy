import { describe, it, expect, beforeEach, vi } from 'vitest'
import { useTriage } from '@/composables/useTriage'

vi.mock('@/api/client', () => ({
  getJson: vi.fn(),
  postJson: vi.fn(),
}))

import * as client from '@/api/client'

describe('useTriage()', () => {
  beforeEach(() => { vi.clearAllMocks() })

  it('returns initial state', () => {
    const triage = useTriage()
    expect(triage.messages.value).toEqual([])
    expect(triage.loading.value).toBe(false)
    expect(triage.error.value).toBeNull()
    expect(triage.isWaiting.value).toBe(false)
    expect(triage.isCompleted.value).toBe(false)
    expect(triage.aiStatus.value).toBe('online')
    expect(triage.draftTriageId.value).toBeNull()
    expect(triage.currentTriageResult.value).toBeNull()
  })

  it('sessionId starts with tri_', () => {
    const triage = useTriage()
    expect(triage.sessionId.value.startsWith('tri_')).toBe(true)
  })

  it('sessionId changes after reset', () => {
    const triage = useTriage()
    const oldId = triage.sessionId.value
    triage.reset()
    expect(triage.sessionId.value).not.toBe(oldId)
  })

  it('addMessage pushes to array with sequential IDs', () => {
    const triage = useTriage()
    triage.addMessage('user', '头痛')
    triage.addMessage('ai', '建议就医', { riskLevel: '中风险' })
    expect(triage.messages.value).toHaveLength(2)
    expect(triage.messages.value[0].id).toBe(0)
    expect(triage.messages.value[1].id).toBe(1)
    expect(triage.messages.value[1].extras?.riskLevel).toBe('中风险')
  })

  it('reset clears all state', () => {
    const triage = useTriage()
    triage.addMessage('user', '头痛')
    triage.isWaiting.value = true
    triage.aiStatus.value = 'generating'
    triage.reset()
    expect(triage.messages.value).toEqual([])
    expect(triage.isWaiting.value).toBe(false)
    expect(triage.aiStatus.value).toBe('online')
  })

  it('consultChat succeeds and posts message', async () => {
    vi.mocked(client.postJson).mockResolvedValue({
      reply: '建议呼吸内科就诊',
      sessionId: 'sess-1',
      draftTriageId: 123,
      recommendedDepartment: '呼吸内科',
      recommendedDoctor: '张医生',
      riskLevel: '中风险',
    })

    const triage = useTriage()
    const originalSessionId = triage.sessionId.value
    const result = await triage.consultChat('咳嗽一周')

    expect(client.postJson).toHaveBeenCalledTimes(1)
    const args = vi.mocked(client.postJson).mock.calls[0]
    expect(args[0]).toBe('/api/ai/consult/chat')
    expect(args[1].message).toBe('咳嗽一周')
    expect(args[1].sessionId).toBe(originalSessionId)
    expect(result.reply).toContain('呼吸内科')
    expect(triage.messages.value).toHaveLength(2)
    expect(triage.isCompleted.value).toBe(true)
    expect(triage.aiStatus.value).toBe('online')
  })

  it('consultChat with answers includes them in request', async () => {
    vi.mocked(client.postJson).mockResolvedValue({ reply: 'ok', sessionId: 'sess-1' })
    const triage = useTriage()
    await triage.consultChat('头痛', [{ question: '持续多久', answer: '3天' }])
    expect(client.postJson).toHaveBeenCalledWith('/api/ai/consult/chat', expect.objectContaining({
      answers: [{ question: '持续多久', answer: '3天' }],
    }))
  })

  it('consultChat failure sets error state', async () => {
    vi.mocked(client.postJson).mockRejectedValue(new Error('API调用失败'))
    const triage = useTriage()
    await expect(triage.consultChat('头痛')).rejects.toThrow('API调用失败')
    expect(triage.aiStatus.value).toBe('error')
    expect(triage.error.value).toBe('API调用失败')
  })

  it('confirmTriage calls postJson', async () => {
    vi.mocked(client.postJson).mockResolvedValue({ triageId: 1, confirmed: true })
    const triage = useTriage()
    const result = await triage.confirmTriage(123)
    expect(client.postJson).toHaveBeenCalledWith('/api/triage/consult', { draftTriageId: 123 })
    expect(result.confirmed).toBe(true)
  })

  it('confirmTriage failure sets error and throws', async () => {
    vi.mocked(client.postJson).mockRejectedValue(new Error('确认失败'))
    const triage = useTriage()
    await expect(triage.confirmTriage(123)).rejects.toThrow('确认失败')
  })

  it('consultChat with doctorId fetches doctor detail', async () => {
    vi.mocked(client.postJson).mockResolvedValue({
      reply: '建议就诊',
      sessionId: 's-1',
      draftTriageId: 1,
      recommendedDepartment: '内科',
      recommendedDoctor: '李医生',
      doctorId: 5,
      riskLevel: '低风险',
    })
    vi.mocked(client.getJson).mockResolvedValue({
      doctorId: 5, name: '李医生', title: '主治医师', departmentId: 1,
    })

    const triage = useTriage()
    await triage.consultChat('头痛')
    expect(client.getJson).toHaveBeenCalledWith('/api/doctor/5')
  })

  it('getTriageResult calls getJson', async () => {
    vi.mocked(client.getJson).mockResolvedValue({ triageId: 1, riskLevel: '低风险' })
    const triage = useTriage()
    const result = await triage.getTriageResult(1)
    expect(client.getJson).toHaveBeenCalledWith('/api/triage/result/1')
    expect(result.riskLevel).toBe('低风险')
    expect(triage.currentTriageResult.value?.riskLevel).toBe('低风险')
  })

  it('exposes all expected properties and functions', () => {
    const triage = useTriage()
    expect(triage.addMessage).toBeInstanceOf(Function)
    expect(triage.consultChat).toBeInstanceOf(Function)
    expect(triage.confirmTriage).toBeInstanceOf(Function)
    expect(triage.getTriageResult).toBeInstanceOf(Function)
    expect(triage.reset).toBeInstanceOf(Function)
  })
})
