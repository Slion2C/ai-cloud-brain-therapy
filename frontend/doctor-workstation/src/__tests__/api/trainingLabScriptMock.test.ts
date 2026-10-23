import { beforeEach, describe, expect, it } from 'vitest'
import { getMockHandler } from '@/api/mockHandlers'
import { resetTrainingMock } from '@/api/trainingMock'
import { labMock } from '@/api/trainingLabMock'
import type { LabScript } from '@/types/training'

async function call(method: string, path: string, body?: unknown) {
  const handler = getMockHandler(method, path)
  if (!handler) throw new Error(`no handler for ${method} ${path}`)
  return (await handler(body)).data
}
const base = '/api/training/cases/3'
const step = (body: unknown) => call('POST', `${base}/stages/1/step`, body)
const refs = (d: any) => d.stages[0].content.labs[0].metrics.map((m: any) => m.reference)

/** Half-right path: one wrong mark, Mentzer off by 0.5, skips ferritin but orders a bone marrow, "just give iron". */
async function flawedPath() {
  await step({ node: 'm1', marks: [2, 3, 0] })
  await step({ node: 's1', picks: ['a'] })
  await step({ node: 'n1', value: 16.3 })
  await step({ node: 'x1', picks: ['t', 'b'] })
  return step({ node: 's2', picks: ['b'] })
}

describe('scripted lab reading in the mock matches LabScripts', () => {
  beforeEach(() => resetTrainingMock())

  it('serves one prompt at a time without answers and enforces the order', async () => {
    const open = await call('POST', `${base}/staged/attempt`, {})
    const view = open.stages[0].content
    expect(view).toMatchObject({ kind: 'MAIN', rangeMode: 'SHOWN', rangesVisible: true, total: 5, steps: [] })
    expect(view.current).toEqual({ id: 'm1', type: 'MARK', intro: null, prompt: '先把你认为关键的异常指标勾出来。', options: null, unit: null })
    expect(view.priors[0].label).toBe('去年体检')
    expect(open.stages[0].key).toBeNull()
    const json = JSON.stringify(open)
    for (const leak of ['credit', 'targets', 'level', 'reveal', 'explain', '铁蛋白', '骨穿']) expect(json).not.toContain(leak)

    await expect(call('PUT', `${base}/stages/1/answer`, { labs: [] })).rejects.toThrow('本题请逐步作答')
    await expect(step({ node: 's1', picks: ['a'] })).rejects.toThrow('请按顺序作答')
    await expect(step({ node: 'm1', marks: [] })).rejects.toThrow('请至少勾选一项指标')
    await expect(step({ node: 'm1', marks: [9] })).rejects.toThrow('检验指标序号无效')
    const next = await step({ node: 'm1', marks: [4, 2, 3, 2] })
    expect(next.stages[0].content.steps[0]).toMatchObject({ answer: { marks: [2, 3, 4] }, rate: 1, targets: [2, 3, 4] })
    expect(next.stages[0].content.current.options.map((o: any) => o.id)).toEqual(['a', 'b', 'c', 'd'])
    await expect(step({ node: 'm1', marks: [2] })).rejects.toThrow('该步骤已作答，不能修改')
    await expect(step({ node: 's1', picks: ['a', 'b'] })).rejects.toThrow('本步只能选一项')
    await expect(step({ node: 's1', picks: ['z'] })).rejects.toThrow('所选项不在本步选项中')
    await expect(call('POST', `${base}/stages/1/submit`, {})).rejects.toThrow('还有步骤未完成')
  })

  it('reveals picked results, has the supervisor order what was missed, and scores each step', async () => {
    await call('POST', `${base}/staged/attempt`, {})
    const last = await flawedPath()
    const steps = last.stages[0].content.steps
    expect(steps.map((s: any) => s.rate)).toEqual([0.5, 1, 0.5, 0, 0.5])
    expect(steps[2]).toMatchObject({ expectedValue: 15.8, tolerance: 0.3 })
    // t and b are the student's picks; ferritin is REQUIRED and was left out, so it is ordered for them.
    expect(steps[3].revealed.map((r: any) => [r.id, r.supervisor])).toEqual([['ti', false], ['bm', false], ['fe', true]])
    expect(steps[3].revealed[1].reaction).toContain('先别急着骨穿')
    expect(steps[4].feedback.find((o: any) => o.id === 'b')).toMatchObject({ picked: true, level: 'PARTIAL' })
    expect(last.stages[0].content.current).toBeNull()
    await expect(step({ node: 's2', picks: ['a'] })).rejects.toThrow('所有步骤已完成，请提交')

    const done = await call('POST', `${base}/stages/1/submit`, {})
    expect(done.stages[0].score.rate).toBe(0.5)
    expect(done.scoreRate).toBe(0.5)
    expect(done.points).toBe(20)
    expect(done.topic).toBe('HEMATOLOGY')
    expect(done.stages[0].key.note).toContain('铁蛋白')
    await expect(step({ node: 's2', picks: ['a'] })).rejects.toThrow('该阶段已提交')
  })

  it('hides reference ranges by stars: 3 until the first mark, 4 until submitting', async () => {
    await call('PUT', '/api/training/teacher/cases/3', { difficulty: 3 })
    const three = await call('POST', `${base}/staged/attempt`, {})
    expect(three.stages[0].content).toMatchObject({ rangeMode: 'AFTER_MARK', rangesVisible: false })
    expect(refs(three).every((r: unknown) => r === null)).toBe(true)
    expect(three.stages[0].content.priors[0].labs[0].metrics[0].reference).toBeNull()
    await expect(call('PUT', '/api/training/teacher/cases/3', { difficulty: 4 })).rejects.toThrow('已有学生作答，不能再修改难度')
    const marked = await step({ node: 'm1', marks: [2, 3, 4] })
    expect(refs(marked)[2]).toBe('女 115-150')

    labMock.reset()
    await call('PUT', '/api/training/teacher/cases/3', { difficulty: 4 })
    await call('POST', `${base}/staged/attempt`, {})
    const last = await flawedPath()
    expect(last.stages[0].content.rangesVisible).toBe(false)
    expect(refs(last).every((r: unknown) => r === null)).toBe(true)
    expect(last.stages[0].content.steps[3].revealed[2].lab.metrics[0].reference).toBeNull()
    const done = await call('POST', `${base}/stages/1/submit`, {})
    expect(refs(done)[2]).toBe('女 115-150')
    expect(done.stages[0].content.steps[3].revealed[2].lab.metrics[0].reference).toBe('女 13-150')
  })

  it('explains only the steps without full marks and counts them by skill in the report', async () => {
    await call('POST', `${base}/staged/attempt`, {})
    await flawedPath()
    await call('POST', `${base}/stages/1/submit`, {})
    const notes = await call('POST', `${base}/ai/explain`, {})
    expect(notes.wrongCount).toBe(4)
    expect(notes.explain.items.map((i: { ref: string }) => i.ref)).toEqual(['Sm1', 'Sn1', 'Sx1', 'Ss2'])
    const report = await call('GET', '/api/training/me/report')
    expect(report.stats.labErrors.map((c: { label: string }) => c.label).sort())
      .toEqual(['判读步骤：下一步', '判读步骤：归类', '判读步骤：计算', '判读步骤：识别'].sort())
  })

  it('creates a draft, needs a script before publishing, and never republishes a retired case', async () => {
    await expect(call('POST', '/api/training/teacher/cases/lab-reading', { registrationId: 1, caseCode: 'LAB-X', title: 't', provenanceType: 'FICTIONAL' }))
      .rejects.toThrow('模拟模式只有挂号 9')
    const draft = await call('POST', '/api/training/teacher/cases/lab-reading', { registrationId: 9, caseCode: 'LAB-X', title: 't', provenanceType: 'FICTIONAL', group: 'CBC' })
    expect(draft).toMatchObject({ status: 'DRAFT', caseType: 'LAB_READING', track: 'LAB', group: 'CBC', difficulty: null })
    expect(draft.stages[0].key.script).toBeNull()
    await expect(call('PUT', '/api/training/teacher/cases/3', { status: 'PUBLISHED' })).rejects.toThrow('发布前请编写分步剧本')

    const script: LabScript = { kind: 'MAIN', nodes: [{ id: 'm1', type: 'MARK', prompt: '勾出关键异常', targets: [2] }], blocks: [] }
    const priors = [{ label: '上次', labs: [{ itemName: '血常规', metrics: [{ index: 0, name: '血红蛋白', value: '118', unit: 'g/L', reference: null }] }] }]
    const edited = await call('PUT', '/api/training/teacher/cases/3/stages/1', { content: { context: '复查', priors }, key: { labs: [], note: 'x', script } })
    expect(edited.stages[0].content).toMatchObject({ context: '复查', priors })
    expect(edited.stages[0].content.labs[0].metrics[2].value).toBe('92')
    expect(edited.stages[0].key).toMatchObject({ note: 'x', script })

    await expect(call('PUT', '/api/training/teacher/cases/3', { group: 'FEVER' })).rejects.toThrow('分组不属于该专栏')
    await expect(call('PUT', '/api/training/teacher/cases/3', { status: 'PUBLISHED' })).rejects.toThrow('发布前请选择专题和难度星级')
    await call('PUT', '/api/training/teacher/cases/3', { topic: 'HEMATOLOGY', difficulty: 2 })
    await expect(call('PUT', '/api/training/teacher/cases/3', { status: 'PUBLISHED' })).rejects.toThrow('发布前请确认')
    await call('PUT', '/api/training/teacher/cases/3', { privacyConfirmed: true })
    const published = await call('PUT', '/api/training/teacher/cases/3', { status: 'PUBLISHED' })
    expect(published.status).toBe('PUBLISHED')
    await call('PUT', '/api/training/teacher/cases/3', { status: 'RETIRED' })
    await expect(call('PUT', '/api/training/teacher/cases/3', { status: 'PUBLISHED' })).rejects.toThrow('已下线的案例不能重新发布')
  })
})
