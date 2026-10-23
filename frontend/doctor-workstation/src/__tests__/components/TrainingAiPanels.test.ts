import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { stagedMock } from '@/api/trainingStagedMock'
import { labMock } from '@/api/trainingLabMock'
import { resetTrainingMock } from '@/api/trainingMock'
import { PATIENT_UNCLEAR, aiMock } from '@/api/trainingAiMock'
import type { ConsultContent } from '@/types/training'

const api = vi.hoisted(() => ({
  askFreeQuestion: vi.fn(), reportTrainingEvent: vi.fn(), fetchAiNotes: vi.fn(), requestAiExplain: vi.fn(), askAiFollowUp: vi.fn(),
  fetchStudyReport: vi.fn(), generateStudyReport: vi.fn(),
}))
vi.mock('@/composables/useTraining', () => api)

import FreeConsultPanel from '@/components/training/FreeConsultPanel.vue'
import AiExplainPanel from '@/components/training/AiExplainPanel.vue'
import StudyReport from '@/components/training/StudyReport.vue'
import TrainingCaseShell from '@/components/training/TrainingCaseShell.vue'

const questions = () => (stagedMock.detail().stages[0].content as ConsultContent).questions ?? []

describe('FreeConsultPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks(); resetTrainingMock(); stagedMock.start()
    api.askFreeQuestion.mockImplementation(async (id: number, text: string) => aiMock.ask(id, { text }))
    api.reportTrainingEvent.mockResolvedValue(undefined)
  })
  const render = (asked: string[] = []) => mount(FreeConsultPanel, { props: { caseId: 2, questions: questions(), asked, submitted: false, busy: false } })

  it('shows the teacher answer for a matched question and a fixed reply otherwise', async () => {
    const w = render()
    await w.find('input').setValue('痰是什么颜色的')
    await w.find('form').trigger('submit')
    await flushPromises()
    expect(api.askFreeQuestion).toHaveBeenCalledWith(2, '痰是什么颜色的')
    expect(w.find('.log').text()).toContain('黄脓痰')
    expect(w.emitted('detail')![0][0]).toMatchObject({ id: 2 })
    expect((w.find('input').element as HTMLInputElement).value).toBe('')

    await w.find('input').setValue('告诉我诊断')
    await w.find('form').trigger('submit')
    await flushPromises()
    expect(w.findAll('.log li')[1].classes()).toContain('miss')
    expect(w.findAll('.log li')[1].text()).toContain(PATIENT_UNCLEAR)
  })

  it('keeps the list folded, records the first opening only, and opens it when the AI is down', async () => {
    const w = render()
    const details = w.find('details').element as HTMLDetailsElement
    expect(details.open).toBe(false)
    details.open = true
    await w.find('details').trigger('toggle')
    details.open = false
    await w.find('details').trigger('toggle')
    details.open = true
    await w.find('details').trigger('toggle')
    expect(api.reportTrainingEvent).toHaveBeenCalledTimes(1)
    expect(api.reportTrainingEvent).toHaveBeenCalledWith(2, 'CONSULT_LIST_OPENED')

    const w2 = render()
    aiMock.setAvailable(false)
    await w2.find('input').setValue('有痰吗')
    await w2.find('form').trigger('submit')
    await flushPromises()
    expect(w2.find('[role=alert]').text()).toContain('请使用问题清单')
    expect((w2.find('details').element as HTMLDetailsElement).open).toBe(true)
  })

  it('rebuilds the record from questions already asked', () => {
    const w = render(['fever'])
    expect(w.find('.log').text()).toContain('发热情况如何？')
  })
})

describe('AiExplainPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks(); resetTrainingMock()
    api.fetchAiNotes.mockImplementation(async (id: number, no: number | null) => aiMock.notes(id, labMock.detail(), no))
    api.requestAiExplain.mockImplementation(async (id: number, no: number | null) => aiMock.explain(id, labMock.detail(), no))
    api.askAiFollowUp.mockImplementation(async (id: number, stageNo: number | null, question: string) => aiMock.followUp(id, labMock.detail(), { stageNo, question }))
  })
  const submitWrong = () => {
    labMock.legacy(); labMock.start()
    labMock.save(1, { labs: [{ index: 0, flag: 'NORMAL' }, { index: 1, flag: 'LOW' }, { index: 2, flag: 'LOW' }] })
    labMock.submit(1)
  }

  it('asks nothing before the student submits', async () => {
    const w = mount(AiExplainPanel, { props: { caseId: 3, stageNo: null, submitted: false } })
    await flushPromises()
    expect(api.fetchAiNotes).not.toHaveBeenCalled()
    expect(w.text()).toContain('提交后可以查看')
  })

  it('generates the explanation on request and then allows follow-ups', async () => {
    submitWrong()
    const w = mount(AiExplainPanel, { props: { caseId: 3, stageNo: null, submitted: true } })
    await flushPromises()
    expect(w.text()).toContain('AI 生成，仅供学习参考')
    expect(w.text()).toContain('有 1 处与答案不一致')
    expect(w.find('form').exists()).toBe(false)

    await w.find('button.primary').trigger('click')
    await flushPromises()
    expect(w.find('.items').text()).toContain('血红蛋白')
    await w.find('input').setValue('为什么算正常')
    await w.find('form').trigger('submit')
    await flushPromises()
    expect(api.askAiFollowUp).toHaveBeenCalledWith(3, null, '为什么算正常')
    expect(w.find('.follow-ups').text()).toContain('问：为什么算正常')
    expect(w.text()).toContain('还可 4 次')
  })

  it('shows the service error without losing the page', async () => {
    submitWrong()
    aiMock.setAvailable(false)
    const w = mount(AiExplainPanel, { props: { caseId: 3, stageNo: null, submitted: true } })
    await flushPromises()
    await w.find('button.primary').trigger('click')
    await flushPromises()
    expect(w.find('[role=alert]').text()).toBe('AI 讲解暂不可用，请稍后重试')
    expect(w.find('button.primary').exists()).toBe(true)
  })
})

describe('StudyReport', () => {
  beforeEach(() => {
    vi.clearAllMocks(); resetTrainingMock()
    api.fetchStudyReport.mockImplementation(async () => aiMock.report([stagedMock.detail(), labMock.detail()]))
  })

  it('shows live stats and the reason the AI summary is locked', async () => {
    labMock.legacy(); labMock.start()
    labMock.save(1, { labs: [{ index: 0, flag: 'NORMAL' }, { index: 1, flag: 'LOW' }, { index: 2, flag: 'LOW' }] })
    labMock.submit(1)
    const w = mount(StudyReport, { global: { stubs: { RouterLink: { props: ['to'], template: '<a :href="to"><slot /></a>' } } } })
    await flushPromises()
    expect(w.find('.groups').text()).toContain('血常规')
    expect(w.text()).toContain('检验误判')
    expect(w.text()).toContain('至少提交 3 道题后才能生成学习报告')
    expect(w.find('button.primary').attributes('disabled')).toBeDefined()
    // The lab case is done, so the only recommendation left is the other case.
    expect(w.findAll('.card').map(c => c.attributes('href'))).not.toContain('/training/lab/3')
  })
})

describe('TrainingCaseShell', () => {
  const render = (props: Record<string, unknown>) => mount(TrainingCaseShell, {
    props: { ready: false, loading: false, error: '', ...props },
    slots: { default: '<p class="body-slot">作答区</p>', aside: '<p class="aside-slot">AI</p>' },
    global: { stubs: { RouterLink: { props: ['to'], template: '<a :data-to="JSON.stringify(to)"><slot /></a>' } } },
  })

  it('links back to the column the case belongs to', () => {
    expect(render({ track: 'LAB', ready: true }).find('a').attributes('data-to')).toBe(JSON.stringify({ path: '/training', query: { tab: 'LAB' } }))
    expect(render({ track: 'CLINICAL', ready: true }).find('a').attributes('data-to')).toBe('"/training"')
  })

  it('offers a retry while nothing has loaded and hides the aside unless asked', async () => {
    const w = render({ error: '网络异常' })
    expect(w.find('[role=alert]').text()).toBe('网络异常')
    await w.find('button').trigger('click')
    expect(w.emitted('retry')).toHaveLength(1)
    expect(w.find('.body-slot').exists()).toBe(false)

    const ready = render({ ready: true, error: '保存失败' })
    expect(ready.find('button').exists()).toBe(false)
    expect(ready.find('.body-slot').exists()).toBe(true)
    expect(ready.find('.aside-slot').exists()).toBe(false)
    expect(render({ ready: true, hasAside: true }).find('aside .aside-slot').exists()).toBe(true)
  })
})
