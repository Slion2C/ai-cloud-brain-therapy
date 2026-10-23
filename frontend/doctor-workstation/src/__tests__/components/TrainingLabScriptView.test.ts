import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { ElMessageBox } from 'element-plus'
import { labMock } from '@/api/trainingLabMock'
import { resetTrainingMock } from '@/api/trainingMock'
import { aiMock } from '@/api/trainingAiMock'

// The API calls are routed to the lab mock so the view is tested against the same rules as the demo.
const api = vi.hoisted(() => ({
  fetchStagedCase: vi.fn(), startStagedAttempt: vi.fn(), saveStageAnswer: vi.fn(), submitStage: vi.fn(), stepLabReading: vi.fn(), reportTrainingEvent: vi.fn(),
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

describe('TrainingLabReadingView (scripted case)', () => {
  beforeEach(() => {
    vi.clearAllMocks(); resetTrainingMock()
    api.fetchStagedCase.mockImplementation(async () => labMock.detail())
    api.startStagedAttempt.mockImplementation(async () => labMock.start())
    api.stepLabReading.mockImplementation(async (_id: number, c: any) => labMock.step(c))
    api.submitStage.mockImplementation(async (_id: number, no: number) => labMock.submit(no))
    api.reportTrainingEvent.mockResolvedValue(undefined)
    api.fetchAiNotes.mockImplementation(async (id: number, no: number | null) => aiMock.notes(id, labMock.detail(), no))
  })

  it('walks the steps one by one, shows revealed results and feedback, then submits', async () => {
    const w = render()
    await flushPromises()
    await w.find('button.primary').trigger('click')
    await flushPromises()

    const confirm = () => w.find('form.current button[type=submit]')
    const submit = () => w.find('.panel > .actions button.primary')
    expect(w.find('.player thead').text()).toContain('去年体检')
    expect(submit().attributes('disabled')).toBeDefined()
    expect(confirm().attributes('disabled')).toBeDefined()

    // MARK: tick rows in the report
    for (const i of [2, 3, 4]) await w.find(`#mark-${i}`).setValue(true)
    expect(w.find('form.current').text()).toContain('已选 3 项')
    await w.find('form.current').trigger('submit')
    await flushPromises()
    expect(api.stepLabReading).toHaveBeenLastCalledWith(3, { node: 'm1', picks: null, marks: [2, 3, 4], value: null })
    expect(w.find('#mark-2').exists()).toBe(false)
    expect(w.find('.history').text()).toContain('本步满分')

    // SINGLE: radio cards
    await w.find('form.current input[value="a"]').setValue(true)
    await w.find('form.current').trigger('submit')
    await flushPromises()

    // NUMBER: comma decimals are accepted
    await w.find('form.current input[inputmode=decimal]').setValue('16，3')
    await w.find('form.current').trigger('submit')
    await flushPromises()
    expect(api.stepLabReading).toHaveBeenLastCalledWith(3, { node: 'n1', picks: null, marks: null, value: 16.3 })
    expect(w.find('.history').text()).toContain('本步得 50%')
    expect(w.find('.history').text()).toContain('参考答案：15.8')

    // MULTI: skip ferritin, order a bone marrow
    await w.find('form.current input[value="t"]').setValue(true)
    await w.find('form.current input[value="b"]').setValue(true)
    await w.find('form.current').trigger('submit')
    await flushPromises()
    const history = w.find('.history').text()
    expect(history).toContain('先别急着骨穿')
    expect(history).toContain('带教补开')
    expect(history).toContain('血清铁蛋白')
    expect(submit().attributes('disabled')).toBeDefined()

    await w.find('form.current input[value="a"]').setValue(true)
    await w.find('form.current').trigger('submit')
    await flushPromises()
    expect(w.find('form.current').exists()).toBe(false)
    expect(w.find('.panel > .actions').text()).toContain('已完成 5 / 5 步')
    await submit().trigger('click')
    await flushPromises()
    expect(api.saveStageAnswer).not.toHaveBeenCalled()
    expect(api.submitStage).toHaveBeenCalledWith(3, 1)
    expect(w.text()).toContain('满分步骤 3 / 5')
    expect(w.text()).toContain('教师说明：小细胞低色素贫血先查铁蛋白')
    expect(w.text()).toContain('所属系统：血液')
  })

  it('tells the student when the ranges are hidden and shows the server error on a step', async () => {
    labMock.updateCase({ difficulty: 4 })
    labMock.start()
    api.stepLabReading.mockRejectedValueOnce(new Error('请按顺序作答'))
    const w = render()
    await flushPromises()
    expect(w.find('.hint').text()).toContain('提交后显示')
    expect(w.findAll('.player tbody tr').every(r => r.text().includes('暂不显示'))).toBe(true)
    await w.find('#mark-2').setValue(true)
    await w.find('form.current').trigger('submit')
    await flushPromises()
    expect(w.find('[role=alert]').text()).toBe('请按顺序作答')
  })

  it('counts an unsent choice on the current step as unsaved', async () => {
    const w = render()
    await flushPromises()
    await w.find('button.primary').trigger('click')
    await flushPromises()
    expect(await router.leave!()).toBe(true)

    await w.find('#mark-2').setValue(true)
    await flushPromises()
    expect(unloadBlocked()).toBe(true)
    vi.mocked(ElMessageBox.confirm).mockRejectedValueOnce('cancel')
    expect(await router.leave!()).toBe(false)

    // Sending the step clears it; the next step starts empty.
    for (const i of [3, 4]) await w.find(`#mark-${i}`).setValue(true)
    await w.find('form.current').trigger('submit')
    await flushPromises()
    expect(unloadBlocked()).toBe(false)
    vi.mocked(ElMessageBox.confirm).mockClear()
    expect(await router.leave!()).toBe(true)
    expect(ElMessageBox.confirm).not.toHaveBeenCalled()
  })
})
