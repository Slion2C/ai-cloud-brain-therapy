import { beforeEach, describe, expect, it } from 'vitest'
import { getMockHandler } from '@/api/mockHandlers'
import { resetTrainingMock } from '@/api/trainingMock'
import { scoreOrder } from '@/api/trainingStagedMock'

async function call(method: string, path: string, body?: unknown) {
  const handler = getMockHandler(method, path)
  if (!handler) throw new Error(`no handler for ${method} ${path}`)
  return (await handler(body)).data
}
const base = '/api/training/cases/2'

describe('staged training mock follows the server rules', () => {
  beforeEach(() => resetTrainingMock())

  it('lists locked questions only after a prerequisite is asked, and all of them after submit', async () => {
    const ids = (d: any) => d.stages[0].content.questions.map((q: any) => q.id)
    const open = await call('POST', `${base}/staged/attempt`, {})
    expect(ids(open)).toEqual(['fever', 'sputum', 'lung'])
    expect(JSON.stringify(open)).not.toContain('"after"')
    await expect(call('POST', `${base}/stages/1/questions/smoke`, {})).rejects.toThrow('请先问相关问题')
    // free text cannot reach a locked question either
    expect((await call('POST', `${base}/stages/1/ask`, { text: '抽烟吗' })).reply.matchedId).toBeNull()
    expect(ids(await call('POST', `${base}/stages/1/questions/sputum`, {}))).toEqual(['fever', 'sputum', 'smoke', 'lung'])
    await call('PUT', `${base}/stages/1/answer`, { impression: '肺炎' })
    expect(ids(await call('POST', `${base}/stages/1/submit`, {}))).toEqual(['fever', 'sputum', 'smoke', 'lung', 'heart'])
  })

  it('unlocks stages in order and reveals each key only after submit', async () => {
    const started = await call('POST', `${base}/staged/attempt`, {})
    expect(started.stages.map((s: any) => s.status)).toEqual(['OPEN', 'LOCKED', 'LOCKED'])
    expect(started.stages[0].key).toBeNull()
    expect(started.stages[1].content).toBeNull()
    await expect(call('PUT', `${base}/stages/2/answer`, { picks: [] })).rejects.toThrow('请先完成上一阶段')
    await expect(call('POST', `${base}/stages/1/submit`, {})).rejects.toThrow('请先写下初步判断')

    await call('PUT', `${base}/stages/1/answer`, { impression: '肺炎' })
    await expect(call('POST', `${base}/stages/1/submit`, {})).rejects.toThrow('至少选择一项')
    await call('POST', `${base}/stages/1/questions/fever`, {})
    const s1 = await call('POST', `${base}/stages/1/submit`, {})
    expect(s1.currentStage).toBe(2)
    expect(s1.stages[0].key.impression).toBe('社区获得性肺炎')
    expect(s1.stages[1].status).toBe('OPEN')
    await expect(call('PUT', `${base}/stages/1/answer`, { impression: 'x' })).rejects.toThrow('不能再修改')
  })

  it('withholds unasked answers and keeps the asked list server-owned', async () => {
    const started = await call('POST', `${base}/staged/attempt`, {})
    expect(started.stages[0].content.physicalExam).toBeNull()
    expect(started.stages[0].content.questions.every((q: any) => q.answer === null)).toBe(true)
    await expect(call('POST', `${base}/stages/1/questions/nope`, {})).rejects.toThrow('问题不存在')
    const asked = await call('POST', `${base}/stages/1/questions/lung`, {})
    expect(asked.stages[0].content.questions.find((q: any) => q.id === 'lung').answer).toContain('湿啰音')
    const saved = await call('PUT', `${base}/stages/1/answer`, { impression: '肺炎', asked: ['fever', 'sputum', 'lung'] })
    expect(saved.stages[0].answer.asked).toEqual(['lung'])
    const s1 = await call('POST', `${base}/stages/1/submit`, {})
    expect(s1.stages[0].score).toEqual({ questionTotal: 5, totalAsked: 1, keyTotal: 3, keyAsked: 1, missedKey: ['fever', 'sputum'] })
    expect(s1.stages[0].content.physicalExam).toContain('湿啰音')
  })

  it('scores orders and always continues with the teacher orders', async () => {
    await call('POST', `${base}/staged/attempt`, {})
    await call('PUT', `${base}/stages/1/answer`, { impression: '肺炎' })
    await call('POST', `${base}/stages/1/questions/fever`, {})
    await call('POST', `${base}/stages/1/submit`, {})
    await expect(call('PUT', `${base}/stages/2/answer`, { picks: [{ code: 'EXAM:99', reason: null }] })).rejects.toThrow('不在本案例的开单范围内')
    await call('PUT', `${base}/stages/2/answer`, { picks: [{ code: 'EXAM:4', reason: null }] })
    const s2 = await call('POST', `${base}/stages/2/submit`, {})
    expect(s2.stages[1].score).toMatchObject({ requiredTotal: 2, requiredHit: 0, unnecessaryPicked: ['EXAM:4'] })
    expect(s2.stages[2].content.exams[0].itemName).toBe('胸部CT')
    expect(s2.stages[2].content.labs[0].itemName).toBe('血常规')
  })

  it('requires previews, every finding and every lab before stage 3 submit', async () => {
    await call('POST', `${base}/staged/attempt`, {})
    await expect(call('GET', `${base}/sources/M1%3A1/preview`)).rejects.toThrow('请先完成上一阶段')
    await call('PUT', `${base}/stages/1/answer`, { impression: '肺炎' })
    await call('POST', `${base}/stages/1/questions/fever`, {})
    await call('POST', `${base}/stages/1/submit`, {})
    await call('PUT', `${base}/stages/2/answer`, { picks: [{ code: 'EXAM:3', reason: null }, { code: 'LAB:5', reason: null }] })
    await call('POST', `${base}/stages/2/submit`, {})

    await expect(call('PUT', `${base}/answers/0`, { decision: 'ACCEPT', reasons: [], note: '' })).rejects.toThrow('请先查看原图')
    await call('GET', `${base}/sources/M1%3A1/preview`)
    await call('PUT', `${base}/answers/0`, { decision: 'ACCEPT', reasons: [], note: '' })
    await call('PUT', `${base}/stages/3/answer`, { labs: [{ index: 0, flag: 'HIGH' }, { index: 1, flag: 'NORMAL' }] })
    await expect(call('POST', `${base}/stages/3/submit`, {})).rejects.toThrow('第2条所见未作答')
    await call('PUT', `${base}/answers/1`, { decision: 'ACCEPT', reasons: [], note: '' })

    const done = await call('POST', `${base}/stages/3/submit`, {})
    expect(done.attemptStatus).toBe('SUBMITTED')
    expect(done.stages[2].score).toEqual({ findingTotal: 2, findingMatched: 1, labTotal: 2, labMatched: 2 })
    expect(done.stages[2].key.findings).toHaveLength(2)
  })

  it('does not publish a staged draft before the privacy check', async () => {
    const draft = await call('POST', '/api/training/teacher/cases/staged', { registrationId: 9, caseCode: 'SC-1', title: 't', provenanceType: 'FICTIONAL' })
    expect(draft.status).toBe('DRAFT')
    await expect(call('PUT', '/api/training/teacher/cases/2', { status: 'PUBLISHED' })).rejects.toThrow('发布前请确认')
    await call('PUT', '/api/training/teacher/cases/2', { privacyConfirmed: true })
    const edited = await call('PUT', '/api/training/teacher/cases/2/stages/1', { key: { impression: '肺炎', note: null } })
    expect(edited.privacyConfirmedAt).toBeNull()
    await call('PUT', '/api/training/teacher/cases/2', { privacyConfirmed: true })
    expect((await call('PUT', '/api/training/teacher/cases/2', { status: 'PUBLISHED' })).status).toBe('PUBLISHED')
  })

  it('scoreOrder ignores optional picks and treats unknown items as unnecessary', () => {
    const key = { items: [{ code: 'A', level: 'REQUIRED' as const, reason: null }, { code: 'B', level: 'OPTIONAL' as const, reason: null }], note: null }
    expect(scoreOrder(key, { picks: [{ code: 'B', reason: null }, { code: 'C', reason: null }] }))
      .toEqual({ requiredTotal: 1, requiredHit: 0, missedRequired: ['A'], unnecessaryPicked: ['C'], optionalPicked: ['B'] })
  })
})
