import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import { ElMessageBox } from 'element-plus'
import type { TrainingCaseDetail } from '@/types/training'

const api = vi.hoisted(() => ({
  fetchTrainingCase: vi.fn(),
  previewTrainingSource: vi.fn(),
  reportTrainingEvent: vi.fn(),
  saveTrainingAnswer: vi.fn(),
  startTrainingAttempt: vi.fn(),
  submitTrainingAttempt: vi.fn(),
  fetchAiNotes: vi.fn(), requestAiExplain: vi.fn(), askAiFollowUp: vi.fn(),
}))

vi.mock('@/composables/useTraining', () => api)
// The leave guard is captured so tests can try to navigate away.
const router = vi.hoisted(() => ({ leave: null as null | (() => unknown) }))
vi.mock('vue-router', () => ({ useRoute: () => ({ params: { id: '1' } }), onBeforeRouteLeave: (g: () => unknown) => { router.leave = g } }))
vi.mock('element-plus', () => ({ ElMessageBox: { confirm: vi.fn().mockResolvedValue('confirm') } }))

import TrainingCaseView from '@/views/TrainingCaseView.vue'
import { LEAVE_CONFIRM } from '@/composables/useTrainingCase'

function detail(overrides: Partial<TrainingCaseDetail> = {}): TrainingCaseDetail {
  return {
    id: 1, caseCode: 'US-ABN-01', title: '演示案例', profile: 'ABDOMINAL_US', category: 'ABNORMAL',
    provenanceType: 'PUBLIC_DATASET', provenance: null, derivationNote: null,
    sources: [{ ref: '11:1', attachmentId: 11, page: 1, purpose: 'ORIGINAL_IMAGE', view: '斜切', organ: '胆囊' }],
    aiFindings: [{ structure: '胆囊', status: 'ABNORMAL', description: '强回声团', measurement: '', origin: 'MODEL_OBSERVATION', sourceRefs: ['11:1'], limitation: '' }],
    qualityIssues: [], missingInformation: [],
    attemptStatus: 'IN_PROGRESS', startedAt: '2026-09-28T09:00:00', submittedAt: null,
    answers: [], previewedRefs: [], teacherFindings: null, answerKey: null, disagreementNote: null,
    ...overrides,
  } as TrainingCaseDetail
}

function render() {
  return mount(TrainingCaseView, { global: { stubs: { RouterLink: true, ElDialog: true } } })
}

// Unmount after each test so an earlier page does not answer the next beforeunload.
enableAutoUnmount(afterEach)

/** Dispatches beforeunload and reports whether the page asked the browser to confirm. */
function unloadBlocked() {
  const e = new Event('beforeunload', { cancelable: true })
  window.dispatchEvent(e)
  return e.defaultPrevented
}

describe('TrainingCaseView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    api.reportTrainingEvent.mockResolvedValue(undefined)
  })

  it('locks the answer area until the finding source has been previewed', async () => {
    api.fetchTrainingCase.mockResolvedValue(detail())
    api.previewTrainingSource.mockResolvedValue({ pageCount: 1, page: 1, dataUrl: 'data:,', extractedText: '' })
    const wrapper = render()
    await flushPromises()

    expect(wrapper.find('fieldset').attributes('disabled')).toBeDefined()
    expect(wrapper.text()).toContain('请先查看本条标注的原图')

    await wrapper.findAll('.refs button')[0].trigger('click')
    await flushPromises()
    expect(api.previewTrainingSource).toHaveBeenCalledWith(1, '11:1')
    expect(wrapper.find('fieldset').attributes('disabled')).toBeUndefined()
  })

  it('shows the teacher version and answer key only after submit', async () => {
    api.fetchTrainingCase.mockResolvedValue(detail({
      previewedRefs: ['11:1'],
      answers: [{ findingIndex: 0, decision: 'REJECT', reasons: ['NO_SOURCE'], note: '', answeredAt: '2026-09-28T09:01:00' }],
    }))
    const wrapper = render()
    await flushPromises()
    expect(wrapper.text()).not.toContain('教师确认版所见')
    expect(wrapper.text()).not.toContain('答案键')
    expect(wrapper.find('.aside').exists()).toBe(false)

    api.submitTrainingAttempt.mockResolvedValue(detail({
      attemptStatus: 'SUBMITTED', submittedAt: '2026-09-28T09:02:00', previewedRefs: ['11:1'],
      answers: [{ findingIndex: 0, decision: 'REJECT', reasons: ['NO_SOURCE'], note: '', answeredAt: '2026-09-28T09:01:00' }],
      teacherFindings: [{ structure: '胆囊', status: 'ABNORMAL', description: '胆囊结石', measurement: '', origin: 'DOCTOR', sourceRefs: ['11:1'], limitation: '' }] as TrainingCaseDetail['teacherFindings'],
      answerKey: [{ findingIndex: 0, expected: 'ACCEPT', keyReasons: [], note: '来源图像可见' }],
      disagreementNote: '无',
    }))
    await wrapper.find('.submit-row button').trigger('click')
    await flushPromises()

    expect(wrapper.text()).toContain('教师确认版所见')
    expect(wrapper.text()).toContain('答案键：应采纳')
    expect(wrapper.text()).toContain('不一致')
    expect(wrapper.find('.finding').classes()).toContain('mismatch')
    expect(api.reportTrainingEvent).toHaveBeenCalledWith(1, 'KEY_VIEWED')
    expect(api.fetchAiNotes).toHaveBeenCalledWith(1, null)
    expect(wrapper.find('.aside').text()).toContain('AI 生成')
  })

  it('asks before leaving with an unsaved decision and lets the student stay', async () => {
    api.fetchTrainingCase.mockResolvedValue(detail({ previewedRefs: ['11:1'] }))
    const wrapper = render()
    await flushPromises()
    expect(await router.leave!()).toBe(true)
    expect(unloadBlocked()).toBe(false)
    expect(ElMessageBox.confirm).not.toHaveBeenCalled()

    await wrapper.find('input[value="ACCEPT"]').setValue(true)
    await flushPromises()
    expect(unloadBlocked()).toBe(true)
    vi.mocked(ElMessageBox.confirm).mockRejectedValueOnce('cancel')
    expect(await router.leave!()).toBe(false)
    expect(ElMessageBox.confirm).toHaveBeenLastCalledWith(LEAVE_CONFIRM, '离开作答页', expect.objectContaining({ confirmButtonText: '离开' }))
    expect(await router.leave!()).toBe(true)            // confirmed this time

    api.saveTrainingAnswer.mockResolvedValue(detail({ previewedRefs: ['11:1'],
      answers: [{ findingIndex: 0, decision: 'ACCEPT', reasons: [], note: '', answeredAt: '2026-09-28T09:01:00' }] }))
    await wrapper.findAll('button').find(b => b.text() === '保存本条')!.trigger('click')
    await flushPromises()
    expect(unloadBlocked()).toBe(false)
    vi.mocked(ElMessageBox.confirm).mockClear()
    expect(await router.leave!()).toBe(true)
    expect(ElMessageBox.confirm).not.toHaveBeenCalled()
  })
})
