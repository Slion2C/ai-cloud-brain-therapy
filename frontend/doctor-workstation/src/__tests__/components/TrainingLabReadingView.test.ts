import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { ElMessageBox } from 'element-plus'
import { labMock } from '@/api/trainingLabMock'
import { resetTrainingMock } from '@/api/trainingMock'
import { aiMock } from '@/api/trainingAiMock'

// The API calls are routed to the lab mock so the view is tested against the same rules as the demo.
const api = vi.hoisted(() => ({
  fetchStagedCase: vi.fn(), startStagedAttempt: vi.fn(), saveStageAnswer: vi.fn(), submitStage: vi.fn(), reportTrainingEvent: vi.fn(),
  fetchAiNotes: vi.fn(), requestAiExplain: vi.fn(), askAiFollowUp: vi.fn(),
}))
vi.mock('@/composables/useTraining', () => api)
// The leave guard is captured so tests can try to navigate away.
const router = vi.hoisted(() => ({ leave: null as null | (() => unknown) }))
vi.mock('vue-router', () => ({ useRoute: () => ({ params: { id: '3' } }), onBeforeRouteLeave: (g: () => unknown) => { router.leave = g } }))
vi.mock('element-plus', () => ({ ElMessageBox: { confirm: vi.fn().mockResolvedValue('confirm') } }))

import TrainingLabReadingView from '@/views/TrainingLabReadingView.vue'

function render() { return mount(TrainingLabReadingView, { global: { stubs: { RouterLink: true } } }) }

// Unmount after each test so an earlier page does not answer the next beforeunload.
enableAutoUnmount(afterEach)

/** Dispatches beforeunload and reports whether the page asked the browser to confirm. */
function unloadBlocked() {
  const e = new Event('beforeunload', { cancelable: true })
  window.dispatchEvent(e)
  return e.defaultPrevented
}

describe('TrainingLabReadingView (legacy per-metric case)', () => {
  beforeEach(() => {
    vi.clearAllMocks(); resetTrainingMock(); labMock.legacy()
    api.fetchStagedCase.mockImplementation(async () => labMock.detail())
    api.startStagedAttempt.mockImplementation(async () => labMock.start())
    api.saveStageAnswer.mockImplementation(async (_id: number, no: number, body: any) => labMock.save(no, body))
    api.submitStage.mockImplementation(async (_id: number, no: number) => labMock.submit(no))
    api.reportTrainingEvent.mockResolvedValue(undefined)
    api.fetchAiNotes.mockImplementation(async (id: number, no: number | null) => aiMock.notes(id, labMock.detail(), no))
    api.requestAiExplain.mockImplementation(async (id: number, no: number | null) => aiMock.explain(id, labMock.detail(), no))
  })

  it('shows the group, not the organ system, before submitting', async () => {
    const w = render()
    await flushPromises()
    expect(w.find('.head').text()).toContain('检验判读 · 血常规')
    expect(w.text()).not.toContain('所属系统')
    expect(w.find('table').exists()).toBe(false)
    expect(w.find('.aside').exists()).toBe(false)
    expect(api.fetchAiNotes).not.toHaveBeenCalled()
  })

  it('judges every item, submits, and reveals the key, score and organ system', async () => {
    const w = render()
    await flushPromises()
    await w.find('button.primary').trigger('click')
    await flushPromises()
    expect(api.startStagedAttempt).toHaveBeenCalledWith(3)
    expect(w.findAll('.scene span').map(s => s.text())).toEqual(['女', '34 岁', '入职体检'])
    const submit = () => w.find('.actions button.primary')
    expect(submit().attributes('disabled')).toBeDefined()

    await w.find('input[name="lab-0"][value="NORMAL"]').setValue(true)
    await w.find('input[name="lab-1"][value="LOW"]').setValue(true)
    expect(w.find('.actions').text()).toContain('已判断 2 / 3 项')
    expect(submit().attributes('disabled')).toBeDefined()
    await w.find('input[name="lab-2"][value="LOW"]').setValue(true)
    expect(submit().attributes('disabled')).toBeUndefined()

    await submit().trigger('click')
    await flushPromises()
    expect(api.saveStageAnswer).toHaveBeenCalledWith(3, 1, { labs: [{ index: 0, flag: 'NORMAL' }, { index: 1, flag: 'LOW' }, { index: 2, flag: 'LOW' }] })
    expect(api.submitStage).toHaveBeenCalledWith(3, 1)
    expect(w.find('.actions').exists()).toBe(false)
    expect(w.text()).toContain('判断一致 2 / 3 项')
    expect(w.text()).toContain('教师说明：血红蛋白要按女性参考范围判断。')
    expect(w.text()).toContain('女性下限 115')
    expect(w.text()).toContain('所属系统：血液')
    expect(w.findAll('tbody tr').map(r => r.classes())).toEqual([['match'], ['mismatch'], ['match']])
    expect(w.findAll('input').every(i => (i.element as HTMLInputElement).closest('fieldset')!.disabled)).toBe(true)
    expect(api.reportTrainingEvent).toHaveBeenLastCalledWith(3, 'KEY_VIEWED', undefined, { stage: 1 })

    // The tutor appears only after submitting and explains the one mismatch.
    expect(api.fetchAiNotes).toHaveBeenCalledWith(3, null)
    expect(w.find('.aside').text()).toContain('有 1 处与答案不一致')
    await w.find('.aside button.primary').trigger('click')
    await flushPromises()
    expect(api.requestAiExplain).toHaveBeenCalledWith(3, null)
    expect(w.find('.aside .items').text()).toContain('血红蛋白')
  })

  it('shows the server error when a draft save fails', async () => {
    labMock.start()
    api.saveStageAnswer.mockRejectedValueOnce(new Error('检验指标序号无效'))
    const w = render()
    await flushPromises()
    await w.findAll('.actions button')[0].trigger('click')
    await flushPromises()
    expect(w.find('[role=alert]').text()).toBe('检验指标序号无效')
  })

  it('asks before leaving with unsaved judgements, not after saving them', async () => {
    const w = render()
    await flushPromises()
    await w.find('button.primary').trigger('click')
    await flushPromises()
    expect(await router.leave!()).toBe(true)

    await w.find('input[name="lab-0"][value="NORMAL"]').setValue(true)
    expect(unloadBlocked()).toBe(true)
    vi.mocked(ElMessageBox.confirm).mockRejectedValueOnce('cancel')
    expect(await router.leave!()).toBe(false)

    await w.findAll('button').find(b => b.text() === '保存草稿')!.trigger('click')
    await flushPromises()
    expect(unloadBlocked()).toBe(false)
    vi.mocked(ElMessageBox.confirm).mockClear()
    expect(await router.leave!()).toBe(true)
    expect(ElMessageBox.confirm).not.toHaveBeenCalled()
  })
})
