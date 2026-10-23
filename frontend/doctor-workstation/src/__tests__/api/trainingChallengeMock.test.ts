import { beforeEach, describe, expect, it } from 'vitest'
import { getMockHandler } from '@/api/mockHandlers'
import { resetTrainingMock } from '@/api/trainingMock'
import { orderRate, pointsOf, stagedRate } from '@/api/trainingStagedMock'

async function call(method: string, path: string, body?: unknown) {
  const handler = getMockHandler(method, path)
  if (!handler) throw new Error(`no handler for ${method} ${path}`)
  return (await handler(body)).data
}
const base = '/api/training/cases/2'

async function finishStagedPerfectly() {
  await call('POST', `${base}/staged/attempt`, {})
  for (const q of ['fever', 'sputum', 'lung']) await call('POST', `${base}/stages/1/questions/${q}`, {})
  await call('PUT', `${base}/stages/1/answer`, { impression: '社区获得性肺炎' })
  await call('POST', `${base}/stages/1/submit`, {})
  await call('PUT', `${base}/stages/2/answer`, { picks: [{ code: 'EXAM:3', reason: null }, { code: 'LAB:5', reason: null }] })
  await call('POST', `${base}/stages/2/submit`, {})
  await call('GET', `${base}/sources/${encodeURIComponent('M1:1')}/preview`)
  await call('PUT', `${base}/answers/0`, { decision: 'ACCEPT', reasons: [], note: '' })
  await call('PUT', `${base}/answers/1`, { decision: 'REJECT', reasons: ['BEYOND_PROVIDED_SCOPE'], note: '' })
  await call('PUT', `${base}/stages/3/answer`, { labs: [{ index: 0, flag: 'HIGH' }, { index: 1, flag: 'NORMAL' }] })
  return call('POST', `${base}/stages/3/submit`, {})
}

describe('challenge scoring in the mock matches TrainingService', () => {
  beforeEach(() => resetTrainingMock())

  it('weights stages 30/30/40 and redistributes when there are no key questions', () => {
    const order = { requiredTotal: 2, requiredHit: 1, missedRequired: ['LAB:5'], unnecessaryPicked: [], optionalPicked: [] }
    const result = { findingTotal: 2, findingMatched: 2, labTotal: 2, labMatched: 1 }
    expect(stagedRate({ questionTotal: 5, totalAsked: 3, keyTotal: 4, keyAsked: 2, missedKey: [] }, order, result)).toBeCloseTo(0.15 + 0.15 + 0.3)
    expect(stagedRate(null, order, result)).toBeCloseTo((0.15 + 0.3) / 0.7)
    expect(orderRate({ ...order, requiredHit: 2, unnecessaryPicked: Array(12).fill('x') })).toBe(0)
    expect(pointsOf(0.8333, 4)).toBe(67)
    expect(pointsOf(null, 4)).toBeNull()
  })

  it('lets the student set a unique display ID that the board shows instead of the login number', async () => {
    expect(await call('GET', '/api/training/me/profile')).toEqual({ username: 'S-DEMO', displayName: 'S-DEMO' })
    await expect(call('PUT', '/api/training/me/profile', { displayName: 'x' })).rejects.toThrow('2 到 16 位')
    await expect(call('PUT', '/api/training/me/profile', { displayName: 'lumen' })).rejects.toThrow('已被使用')
    await expect(call('PUT', '/api/training/me/profile', { displayName: 's101' })).rejects.toThrow('已被使用')
    expect(await call('PUT', '/api/training/me/profile', { displayName: ' 小白 ' })).toEqual({ username: 'S-DEMO', displayName: '小白' })
    await finishStagedPerfectly()
    const board = await call('GET', '/api/training/leaderboard')
    expect(board.ranking.find((r: any) => r.me).studentId).toBe('小白')
    expect(JSON.stringify(board.ranking)).not.toContain('S101')
  })

  it('reports rate and points after the last stage and ranks the student on the board', async () => {
    expect((await call('GET', `${base}/staged`)).points).toBeNull()
    const done = await finishStagedPerfectly()
    expect(done.scoreRate).toBe(1)
    expect(done.points).toBe(40)

    const board = await call('GET', '/api/training/leaderboard')
    expect(board.ranking.map((r: any) => [r.studentId, r.points])).toEqual([['小林', 52], ['Lumen', 50], ['S-DEMO', 40], ['S103', 24]])
    // S102 aced the 2-star lab case: 10 + 40
    expect(board.me).toMatchObject({ rank: 3, points: 40, solved: 1 })
    const group = (track: string, g: string) => board.tracks.find((t: any) => t.track === track).groups.find((x: any) => x.group === g)
    const fever = group('CLINICAL', 'FEVER').cases[0]
    expect(fever).toMatchObject({ challengers: 3, myStatus: 'SUBMITTED', myPoints: 40, maxPoints: 40, origin: 'LIBRARY', fresh: false, topic: 'RESPIRATORY' })
    expect(fever.avgRate).toBeCloseTo(0.8)
    // Only 2 students did the 1-star case, so its average stays hidden; not submitted by me, so no topic either.
    expect(group('IMAGING', 'ABDOMINAL_US').cases[0]).toMatchObject({ avgRate: null, topic: null })
    expect(group('LAB', 'CBC').cases[0]).toMatchObject({ caseType: 'LAB_READING', fresh: true, topic: null })
    // Empty groups are left out, empty tracks stay.
    expect(board.tracks.map((t: any) => [t.track, t.groups.length])).toEqual([['CLINICAL', 1], ['IMAGING', 1], ['ECG', 0], ['LAB', 1]])
  })

  it('hides the topic from the case list until the student submits', async () => {
    const before = await call('GET', '/api/training/cases')
    expect(before.map((c: any) => [c.id, c.topic, c.track, c.group])).toEqual([[1, null, 'IMAGING', 'ABDOMINAL_US'], [2, null, 'CLINICAL', 'FEVER'], [3, null, 'LAB', 'CBC']])
    await finishStagedPerfectly()
    const after = await call('GET', '/api/training/cases')
    expect(after.find((c: any) => c.id === 2).topic).toBe('RESPIRATORY')
    expect(after.find((c: any) => c.id === 1).topic).toBeNull()
  })

  it('checks the group against the track and requires one before publishing', async () => {
    await expect(call('PUT', '/api/training/teacher/cases/2', { group: 'CBC' })).rejects.toThrow('分组不属于该专栏')
    await expect(call('PUT', '/api/training/teacher/cases/1', { origin: 'X' })).rejects.toThrow('题目来源无效')
    const moved = await call('PUT', '/api/training/teacher/cases/2', { group: 'URINE', origin: 'TEACHER' })
    expect(moved).toMatchObject({ group: 'URINE', origin: 'TEACHER' })
    // Board metadata leaves the privacy confirmation in place.
    expect(moved.privacyConfirmedAt).not.toBeNull()
    await call('PUT', '/api/training/teacher/cases/2', { status: 'DRAFT', group: '' })
    await expect(call('PUT', '/api/training/teacher/cases/2', { status: 'PUBLISHED' })).rejects.toThrow('发布前请选择分组')
  })

  it('locks the stars after a submission and blocks publishing without topic and stars', async () => {
    await finishStagedPerfectly()
    await expect(call('PUT', '/api/training/teacher/cases/2', { difficulty: 4 })).rejects.toThrow('已有学生提交，不能再修改难度')
    expect((await call('PUT', '/api/training/teacher/cases/2', { topic: 'GENERAL' })).topic).toBe('GENERAL')
    await expect(call('PUT', '/api/training/teacher/cases/2', { topic: 'XX' })).rejects.toThrow('专题无效')

    resetTrainingMock()
    await call('POST', '/api/training/teacher/cases/staged', { registrationId: 9, caseCode: 'SC-X', title: 't', provenanceType: 'FICTIONAL', topic: null, difficulty: null })
    await call('PUT', '/api/training/teacher/cases/2', { privacyConfirmed: true })
    await expect(call('PUT', '/api/training/teacher/cases/2', { status: 'PUBLISHED' })).rejects.toThrow('发布前请选择专题和难度星级')
  })

  it('stores the AI suggestion without changing the confirmed stars', async () => {
    const c = await call('POST', '/api/training/teacher/cases/2/difficulty/ai', {})
    expect(c.difficultyAi).toBe(3)
    expect(c.difficultyAiReasons.length).toBeGreaterThan(0)
    expect(c.difficulty).toBe(2)
  })
})
