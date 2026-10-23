import { beforeEach, describe, expect, it } from 'vitest'
import { getMockHandler } from '@/api/mockHandlers'
import { resetTrainingMock } from '@/api/trainingMock'

async function call(method: string, path: string, body?: unknown) {
  const handler = getMockHandler(method, path)
  if (!handler) throw new Error(`no handler for ${method} ${path}`)
  return (await handler(body)).data
}

const accept = { decision: 'ACCEPT', reasons: [], note: '' }
const reject = { decision: 'REJECT', reasons: ['NO_SOURCE'], note: '' }

describe('training mock follows the server rules', () => {
  beforeEach(() => resetTrainingMock())

  it('blocks an answer until the finding source was previewed', async () => {
    await call('POST', '/api/training/cases/1/attempt', {})
    await expect(call('PUT', '/api/training/cases/1/answers/0', accept)).rejects.toThrow('请先查看原图')

    await call('GET', `/api/training/cases/1/sources/${encodeURIComponent('11:1')}/preview`)
    const detail = await call('PUT', '/api/training/cases/1/answers/0', accept)
    expect(detail.previewedRefs).toEqual(['11:1'])
    expect(detail.answers).toHaveLength(1)
  })

  it('hides the answer key and teacher version until submit, then locks the attempt', async () => {
    await call('POST', '/api/training/cases/1/attempt', {})
    await call('GET', `/api/training/cases/1/sources/${encodeURIComponent('11:1')}/preview`)
    await call('PUT', '/api/training/cases/1/answers/0', accept)
    const before = await call('PUT', '/api/training/cases/1/answers/1', reject)
    expect(before.answerKey).toBeNull()
    expect(before.teacherFindings).toBeNull()

    const after = await call('POST', '/api/training/cases/1/submit', {})
    expect(after.attemptStatus).toBe('SUBMITTED')
    expect(after.answerKey).toHaveLength(2)
    await expect(call('POST', '/api/training/cases/1/submit', {})).rejects.toThrow('不能重复提交')
    await expect(call('PUT', '/api/training/cases/1/answers/0', accept)).rejects.toThrow('不能再修改')
  })

  it('rejects submit while a finding is unanswered or a rejection has no reason', async () => {
    await call('POST', '/api/training/cases/1/attempt', {})
    await call('PUT', '/api/training/cases/1/answers/1', { ...reject, reasons: [] })
    await expect(call('POST', '/api/training/cases/1/submit', {})).rejects.toThrow('第1条所见未作答')
  })

  it('accepts the demo invite code in any case and with or without the dash', async () => {
    await expect(call('POST', '/api/doctor/student-register', { username: 'S01', password: 'secret1', inviteCode: 'demo1train' })).resolves.toEqual({ username: 'S01' })
    await expect(call('POST', '/api/doctor/student-register', { username: 'S01', password: 'secret1', inviteCode: 'WRONG' })).rejects.toThrow('邀请码无效')
  })

  it('uses the same ASCII anonymous login rule as the registration page', async () => {
    await expect(call('POST', '/api/doctor/student-register', { username: '影像学习者', password: 'secret1', inviteCode: 'DEMO1TRAIN' })).rejects.toThrow('以英文字母开头')
    await expect(call('POST', '/api/doctor/student-register', { username: '1team', password: 'secret1', inviteCode: 'DEMO1TRAIN' })).rejects.toThrow('以英文字母开头')
  })
})
