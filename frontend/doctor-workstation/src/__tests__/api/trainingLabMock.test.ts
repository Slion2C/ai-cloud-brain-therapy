import { beforeEach, describe, expect, it } from 'vitest'
import { getMockHandler } from '@/api/mockHandlers'
import { resetTrainingMock } from '@/api/trainingMock'
import { labMock } from '@/api/trainingLabMock'

async function call(method: string, path: string, body?: unknown) {
  const handler = getMockHandler(method, path)
  if (!handler) throw new Error(`no handler for ${method} ${path}`)
  return (await handler(body)).data
}
const base = '/api/training/cases/3'

describe('legacy lab-reading case in the mock matches TrainingService', () => {
  beforeEach(() => { resetTrainingMock(); labMock.legacy() })

  it('locks the report until started and keeps key and topic back until submitted', async () => {
    const locked = await call('GET', `${base}/staged`)
    expect(locked.stages[0]).toMatchObject({ stageType: 'LAB', status: 'LOCKED', content: null })
    expect(locked.topic).toBeNull()

    const open = await call('POST', `${base}/staged/attempt`, {})
    expect(open.stages[0].status).toBe('OPEN')
    expect(open.stages[0].content.labs[0].metrics).toHaveLength(3)
    expect(open.stages[0].key).toBeNull()
    await expect(call('PUT', `${base}/stages/1/answer`, { labs: [{ index: 5, flag: 'HIGH' }] })).rejects.toThrow('检验指标序号无效')
    await call('PUT', `${base}/stages/1/answer`, { labs: [{ index: 0, flag: 'NORMAL' }] })
    await expect(call('POST', `${base}/stages/1/submit`, {})).rejects.toThrow('还有第2项检验指标未判断')
  })

  it('scores matched items over all items and finishes the attempt in one stage', async () => {
    await call('POST', `${base}/staged/attempt`, {})
    // Falls for the trap: judges the female haemoglobin against the male range.
    await call('PUT', `${base}/stages/1/answer`, { labs: [{ index: 0, flag: 'NORMAL' }, { index: 1, flag: 'LOW' }, { index: 2, flag: 'LOW' }] })
    const done = await call('POST', `${base}/stages/1/submit`, {})
    expect(done.attemptStatus).toBe('SUBMITTED')
    expect(done.stages[0].score).toMatchObject({ labTotal: 3, labMatched: 2 })
    expect(done.scoreRate).toBeCloseTo(0.6667)
    expect(done.points).toBe(13)
    expect(done.topic).toBe('HEMATOLOGY')
    expect(done.stages[0].key.note).toContain('女性')
    await expect(call('PUT', `${base}/stages/1/answer`, { labs: [] })).rejects.toThrow('该阶段已提交')

    const board = await call('GET', '/api/training/leaderboard')
    const cbc = board.tracks.find((t: any) => t.track === 'LAB').groups[0].cases[0]
    expect(cbc).toMatchObject({ myStatus: 'SUBMITTED', myPoints: 13, maxPoints: 20, topic: 'HEMATOLOGY' })
  })
})
