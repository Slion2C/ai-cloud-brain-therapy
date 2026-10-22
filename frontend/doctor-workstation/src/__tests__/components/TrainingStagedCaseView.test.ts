import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { ElMessageBox } from 'element-plus'
import { stagedMock } from '@/api/trainingStagedMock'
import { resetTrainingMock } from '@/api/trainingMock'
import { aiMock } from '@/api/trainingAiMock'
import type { ResultAnswer, ResultContent, StagedDetail } from '@/types/training'

// The API calls are routed to the staged mock so the view is tested against the same rules as the demo.
const api = vi.hoisted(() => ({
  fetchStagedCase: vi.fn(), startStagedAttempt: vi.fn(), askConsultQuestion: vi.fn(), saveStageAnswer: vi.fn(), submitStage: vi.fn(),
  saveTrainingAnswer: vi.fn(), previewTrainingSource: vi.fn(), reportTrainingEvent: vi.fn(),
  askFreeQuestion: vi.fn(), fetchAiNotes: vi.fn(), requestAiExplain: vi.fn(), askAiFollowUp: vi.fn(),
  generateResultSynthesis: vi.fn(),
  fetchLearningCapability: vi.fn().mockResolvedValue({ enabled: false }),
}))
vi.mock('@/composables/useTraining', () => api)
// The leave guard is captured so tests can try to navigate away.
const router = vi.hoisted(() => ({ leave: null as null | (() => unknown) }))
vi.mock('vue-router', () => ({ useRoute: () => ({ params: { id: '2' } }), onBeforeRouteLeave: (g: () => unknown) => { router.leave = g } }))
vi.mock('element-plus', () => ({ ElMessageBox: { confirm: vi.fn().mockResolvedValue('confirm') } }))

import TrainingStagedCaseView from '@/views/TrainingStagedCaseView.vue'

function render() {
  return mount(TrainingStagedCaseView, { global: { stubs: { RouterLink: true, ElDialog: true, ElSteps: true, ElStep: true } } })
}

// Unmount after each test so an earlier page does not answer the next beforeunload.
enableAutoUnmount(afterEach)

/** Dispatches beforeunload and reports whether the page asked the browser to confirm. */
function unloadBlocked() {
  const e = new Event('beforeunload', { cancelable: true })
  window.dispatchEvent(e)
  return e.defaultPrevented
}

describe('TrainingStagedCaseView', () => {
  beforeEach(() => {
    vi.clearAllMocks(); resetTrainingMock()
    api.fetchStagedCase.mockImplementation(async () => stagedMock.detail())
    api.startStagedAttempt.mockImplementation(async () => stagedMock.start())
    api.askConsultQuestion.mockImplementation(async (_id: number, q: string) => stagedMock.ask(q))
    api.saveStageAnswer.mockImplementation(async (_id: number, no: number, body: unknown) => stagedMock.save(no, body))
    api.submitStage.mockImplementation(async (_id: number, no: number) => stagedMock.submit(no))
    api.reportTrainingEvent.mockResolvedValue(undefined)
    api.askFreeQuestion.mockImplementation(async (id: number, text: string) => aiMock.ask(id, { text }))
    api.fetchAiNotes.mockImplementation(async (id: number, no: number | null) => aiMock.notes(id, stagedMock.detail(), no))
  })

  function resultStage(real = true) {
    stagedMock.start()
    stagedMock.ask('sputum')
    stagedMock.save(1, { impression: '首要诊断：肺炎\n鉴别诊断：肺栓塞\n下一步：胸部CT' })
    stagedMock.submit(1)
    stagedMock.save(2, { picks: [{ code: 'EXAM:3', reason: null }] })
    stagedMock.submit(2)
    const detail: StagedDetail = JSON.parse(JSON.stringify(stagedMock.detail()))
    if (real) detail.provenanceType = 'AUTHORIZED_DEIDENTIFIED'
    const content = detail.stages[2].content as ResultContent
    content.exams[0].findings = []
    content.exams[0].sources = []
    content.exams[0].qualityIssues = ['演示病例，无真实影像附件']
    api.fetchStagedCase.mockImplementation(async () => JSON.parse(JSON.stringify(detail)))
    api.saveStageAnswer.mockImplementation(async (_id: number, no: number, body: ResultAnswer) => {
      detail.stages[no - 1].answer = body
      return JSON.parse(JSON.stringify(detail))
    })
    return detail
  }

  it('reveals the optional learning workspace only when the server capability is enabled', async () => {
    resultStage()
    api.fetchLearningCapability.mockResolvedValueOnce({ enabled: true })
    const wrapper = mount(TrainingStagedCaseView, { global: { stubs: { RouterLink: true, TrainingReasoningEditor: true } } })
    await flushPromises()
    expect(wrapper.find('training-reasoning-editor-stub').exists()).toBe(true)
    expect(wrapper.findAll('nav.step-nav button')).toHaveLength(4)
  })

  it('generates an editable clinical synthesis, saves it, and restores it without range buttons', async () => {
    const detail = resultStage()
    const summary = '白细胞12.5×10^9/L，结合咳嗽和初步判断，考虑肺炎可能，缺少影像证据，尚不能确诊。'
    api.generateResultSynthesis.mockResolvedValue({ summary })
    const wrapper = render()
    await flushPromises()
    expect(wrapper.text()).toContain('12.5')
    expect(wrapper.text()).toContain('无真实影像附件')
    expect(wrapper.findAll('input[type=radio]')).toHaveLength(0)
    expect(wrapper.text()).not.toContain('逐条判断 AI 所见')
    expect(wrapper.find('.result .actions button.primary').attributes('disabled')).toBeDefined()
    await wrapper.findAll('button').find(b => b.text() === '生成综合总结草稿')!.trigger('click')
    await flushPromises()
    expect(api.generateResultSynthesis).toHaveBeenCalledWith(2)
    expect((wrapper.find('.synthesis textarea').element as HTMLTextAreaElement).value).toBe(summary)
    expect(unloadBlocked()).toBe(true)
    const edited = summary + '\n下一步核对胸部影像并评估风险。'
    await wrapper.find('.synthesis textarea').setValue(edited)
    await wrapper.findAll('button').find(b => b.text() === '保存总结草稿')!.trigger('click')
    await flushPromises()
    expect(api.saveStageAnswer).toHaveBeenLastCalledWith(2, 3, { labs: [], summary: edited })
    expect(unloadBlocked()).toBe(false)
    wrapper.unmount()
    const reloaded = render()
    await flushPromises()
    expect((reloaded.find('.synthesis textarea').element as HTMLTextAreaElement).value).toBe(edited)
    api.submitStage.mockImplementation(async () => {
      detail.attemptStatus = 'SUBMITTED'
      detail.stages[2].status = 'SUBMITTED'
      detail.stages[2].score = { findingTotal: 0, findingMatched: 0, labTotal: 0, labMatched: 0, assessment: 'UNSCORABLE' }
      return detail
    })
    await reloaded.find('.result .actions button.primary').trigger('click')
    await flushPromises()
    expect(api.submitStage).toHaveBeenCalledWith(2, 3)
    expect(reloaded.text()).toContain(edited)
    expect(reloaded.text()).toContain('待教师复核')
  })

  it('preserves a typed summary when generation fails or replacement is cancelled', async () => {
    resultStage()
    const wrapper = render()
    await flushPromises()
    const summary = '手工总结：白细胞12.5，结合病史进一步评估肺炎，尚需核对胸部影像。'
    await wrapper.find('.synthesis textarea').setValue(summary)
    vi.mocked(ElMessageBox.confirm).mockRejectedValueOnce('cancel')
    const generate = wrapper.findAll('button').find(b => b.text() === '生成综合总结草稿')!
    await generate.trigger('click')
    await flushPromises()
    expect(api.generateResultSynthesis).not.toHaveBeenCalled()
    api.generateResultSynthesis.mockRejectedValue(new Error('AI 总结暂不可用'))
    await generate.trigger('click')
    await flushPromises()
    expect((wrapper.find('.synthesis textarea').element as HTMLTextAreaElement).value).toBe(summary)
    expect(wrapper.text()).toContain('AI 总结暂不可用')
    expect(wrapper.find('.result .actions button.primary').attributes('disabled')).toBeUndefined()
  })

  it('keeps per-metric judgments for fictional result exercises', async () => {
    resultStage(false)
    const wrapper = render()
    await flushPromises()
    expect(wrapper.find('.synthesis').exists()).toBe(false)
    expect(wrapper.findAll('input[type=radio]')).toHaveLength(6)
    expect(wrapper.text()).toContain('检验结果：判断每项是否异常')
  })

  it('requires each real-case judgement part before stage 1 can be submitted', async () => {
    api.fetchStagedCase.mockImplementation(async () => ({ ...stagedMock.detail(), provenanceType: 'AUTHORIZED_DEIDENTIFIED', attemptStatus: 'NOT_STARTED', currentStage: 0 }))
    api.startStagedAttempt.mockImplementation(async () => ({ ...stagedMock.start(), provenanceType: 'AUTHORIZED_DEIDENTIFIED' }))
    const wrapper = render()
    await flushPromises()
    await wrapper.find('button.primary').trigger('click')
    await flushPromises()
    const submit = wrapper.find('.actions button.primary')
    expect(submit.attributes('disabled')).toBeDefined()
    expect(wrapper.text()).toContain('还需要填写：首要诊断、鉴别诊断、下一步')
    const fields = wrapper.findAll('.real-parts input, .real-parts textarea')
    await fields[0].setValue('急性脑梗死')
    await fields[1].setValue('脑出血、低血糖')
    expect(submit.attributes('disabled')).toBeDefined()
    await fields[2].setValue('完善头颅CT，监测血压')
    expect(submit.attributes('disabled')).toBeUndefined()
    expect(wrapper.text()).toContain('三项都已填写，可以提交。')
  })

  it('keeps multiline real-case plans when saving and reloading a draft', async () => {
    stagedMock.start()
    const detail = () => ({ ...stagedMock.detail(), provenanceType: 'AUTHORIZED_DEIDENTIFIED' })
    api.fetchStagedCase.mockImplementation(async () => detail())
    api.saveStageAnswer.mockImplementation(async (_id: number, no: number, body: unknown) => {
      stagedMock.save(no, body)
      return detail()
    })
    const wrapper = render()
    await flushPromises()
    expect(unloadBlocked()).toBe(false)
    const fields = wrapper.findAll('.real-parts input, .real-parts textarea')
    await fields[0].setValue('急性脑梗死')
    await fields[1].setValue('脑出血')
    const plan = '完善头颅CT\n监测血压和肢体肌力'
    await fields[2].setValue(plan)
    expect(unloadBlocked()).toBe(true)
    await wrapper.findAll('button').find(b => b.text() === '保存草稿')!.trigger('click')
    await flushPromises()
    expect(api.saveStageAnswer).toHaveBeenCalledWith(2, 1, {
      impression: `首要诊断：急性脑梗死\n鉴别诊断：脑出血\n下一步：${plan}`,
    })
    expect((wrapper.find('.real-parts textarea').element as HTMLTextAreaElement).value).toBe(plan)
    expect(unloadBlocked()).toBe(false)
    wrapper.unmount()
    const reloaded = render()
    await flushPromises()
    expect((reloaded.find('.real-parts textarea').element as HTMLTextAreaElement).value).toBe(plan)
    expect(unloadBlocked()).toBe(false)
  })

  it('offers the start button when the server reports NOT_STARTED', async () => {
    // The real API sends NOT_STARTED with currentStage 0 before the first attempt, not null.
    api.fetchStagedCase.mockImplementation(async () => ({ ...stagedMock.detail(), attemptStatus: 'NOT_STARTED', currentStage: 0 }))
    const wrapper = render()
    await flushPromises()

    expect(wrapper.find('.step-nav').exists()).toBe(false)
    await wrapper.find('button.primary').trigger('click')
    await flushPromises()
    expect(api.startStagedAttempt).toHaveBeenCalledWith(2)
    expect(wrapper.find('textarea').exists()).toBe(true)
    expect(api.reportTrainingEvent).toHaveBeenCalledTimes(1)
  })

  it('reveals only the answers of asked questions and flags missed key questions', async () => {
    const wrapper = render()
    await flushPromises()
    await wrapper.find('button.primary').trigger('click')
    await flushPromises()

    // Only the chief complaint and the question prompts are visible at first.
    expect(wrapper.text()).toContain('咳嗽、咳痰两周')
    expect(wrapper.text()).toContain('痰的颜色和量？')
    expect(wrapper.text()).not.toContain('黄脓痰')
    expect(wrapper.text()).not.toContain('湿啰音')
    await wrapper.find('textarea').setValue('肺炎')
    expect(wrapper.find('.actions button.primary').attributes('disabled')).toBeDefined()

    const askBtn = wrapper.findAll('button.ask').find(b => b.text() === '痰的颜色和量？')!
    await askBtn.trigger('click')
    await flushPromises()
    expect(api.askConsultQuestion).toHaveBeenCalledWith(2, 'sputum')
    expect(wrapper.text()).toContain('黄脓痰')
    expect(wrapper.text()).not.toContain('湿啰音')
    // The typed impression survives the ask round trip.
    expect((wrapper.find('textarea').element as HTMLTextAreaElement).value).toBe('肺炎')

    await wrapper.find('.actions button.primary').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('关键问题问到 1 / 3')
    expect(wrapper.text()).toContain('漏问的关键问题：发热情况如何？、肺部听诊')
    expect(wrapper.text()).toContain('湿啰音')
  })

  it('lists follow-up questions only after the question that leads to them', async () => {
    const wrapper = render()
    await flushPromises()
    await wrapper.find('button.primary').trigger('click')
    await flushPromises()
    const prompts = () => wrapper.findAll('button.ask').map(b => b.text())
    expect(prompts()).not.toContain('平时抽烟喝酒吗？')
    expect(prompts()).not.toContain('心脏听诊')
    expect(wrapper.find('.follow').exists()).toBe(false)

    await wrapper.findAll('button.ask').find(b => b.text() === '痰的颜色和量？')!.trigger('click')
    await flushPromises()
    expect(wrapper.find('.follow').text()).toContain('可以接着问')
    expect(wrapper.find('.follow').text()).toContain('平时抽烟喝酒吗？')
    expect(prompts()).not.toContain('心脏听诊')

    await wrapper.find('.follow button.ask').trigger('click')
    await flushPromises()
    expect(api.askConsultQuestion).toHaveBeenLastCalledWith(2, 'smoke')
    expect(wrapper.text()).toContain('烟不抽')
    // nothing new was unlocked and the suggestion was asked, so the hint goes away
    expect(wrapper.find('.follow').exists()).toBe(false)
  })

  it('shows the teacher impression after stage 1 and then unlocks ordering', async () => {
    const wrapper = render()
    await flushPromises()
    await wrapper.find('button.primary').trigger('click')
    await flushPromises()

    const nav = () => wrapper.findAll('.step-nav button')
    expect(nav()).toHaveLength(4)
    expect(nav()[0].attributes('aria-current')).toBe('step')
    expect(nav()[0].find('.dot').text()).toBe('1')
    expect(nav()[1].attributes('disabled')).toBeDefined()
    expect(wrapper.text()).not.toContain('社区获得性肺炎')

    await wrapper.find('button.ask').trigger('click')
    await flushPromises()
    await wrapper.find('textarea').setValue('肺炎')
    await wrapper.find('.actions button.primary').trigger('click')
    await flushPromises()

    expect(api.saveStageAnswer).toHaveBeenCalledWith(2, 1, { impression: '肺炎' })
    expect(wrapper.text()).toContain('社区获得性肺炎')
    expect(nav()[1].attributes('disabled')).toBeUndefined()
    expect(nav()[0].find('.dot').text()).toBe('✓')
    expect(nav()[0].text()).toContain('已完成')
    expect(api.reportTrainingEvent).toHaveBeenCalledWith(2, 'KEY_VIEWED', undefined, { stage: 1 })
  })

  it('compares the student orders with the teacher key after stage 2', async () => {
    stagedMock.start(); stagedMock.ask('fever'); stagedMock.save(1, { impression: '肺炎' }); stagedMock.submit(1)
    const wrapper = render()
    await flushPromises()
    expect(wrapper.text()).toContain('阶段 2')

    await wrapper.findAll('input[type=checkbox]')[1].trigger('change') // 头颅CT, marked unnecessary
    await wrapper.find('.actions button.primary').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('必开项目命中 0 / 2')
    expect(wrapper.text()).toContain('多开')
    expect(wrapper.text()).toContain('漏开')
    expect(wrapper.text()).toContain('下一阶段按教师的开单给出结果')
  })

  it('treats a typed impression as unsaved until the draft is saved', async () => {
    const wrapper = render()
    await flushPromises()
    await wrapper.find('button.primary').trigger('click')
    await flushPromises()
    expect(await router.leave!()).toBe(true)
    expect(unloadBlocked()).toBe(false)

    await wrapper.find('textarea').setValue('肺炎')
    expect(unloadBlocked()).toBe(true)
    vi.mocked(ElMessageBox.confirm).mockRejectedValueOnce('cancel')
    expect(await router.leave!()).toBe(false)
    // Asking a question keeps the typed text, which is still not saved.
    await wrapper.findAll('button.ask').find(b => b.text() === '痰的颜色和量？')!.trigger('click')
    await flushPromises()
    expect(unloadBlocked()).toBe(true)

    await wrapper.findAll('button').find(b => b.text() === '保存草稿')!.trigger('click')
    await flushPromises()
    expect(unloadBlocked()).toBe(false)
    vi.mocked(ElMessageBox.confirm).mockClear()
    expect(await router.leave!()).toBe(true)
    expect(ElMessageBox.confirm).not.toHaveBeenCalled()
  })
})
