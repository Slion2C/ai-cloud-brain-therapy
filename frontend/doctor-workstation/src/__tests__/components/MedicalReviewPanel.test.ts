import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import type { TrainingCaseReview } from '@/types/training'

const api = vi.hoisted(() => ({ listCaseReviews: vi.fn(), fetchReviewCoverage: vi.fn(), submitCaseReview: vi.fn() }))
vi.mock('@/composables/useTraining', () => api)
vi.mock('@/api/client', () => ({ getDoctorInfo: () => ({ id: 7 }) }))

import MedicalReviewPanel from '@/components/training/MedicalReviewPanel.vue'

const item = (extra: Partial<TrainingCaseReview> = {}): TrainingCaseReview => ({
  caseId: 5, caseCode: 'SC-01', title: '发热咳嗽', caseType: 'STAGED', track: 'CLINICAL', topic: 'RESPIRATORY', topicLabel: '呼吸',
  caseStatus: 'PUBLISHED', status: 'UNREVIEWED', latest: null, ...extra,
})

describe('MedicalReviewPanel', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    sessionStorage.clear()
    api.listCaseReviews.mockResolvedValue([item(), item({ caseId: 6, caseCode: 'SC-02', status: 'APPROVED' }), item({ caseId: 7, caseCode: 'SC-03', status: 'STALE' })])
    api.fetchReviewCoverage.mockResolvedValue({ rows: [{ track: 'CLINICAL', topic: 'RESPIRATORY', topicLabel: '呼吸', published: 3, approved: 1 }],
      gaps: [{ track: 'CLINICAL', trackLabel: '临床思维', topics: ['神经'] }], published: 3, approved: 1 })
  })

  it('shows coverage gaps and lists only cases that still need review', async () => {
    const w = mount(MedicalReviewPanel)
    await flushPromises()
    expect(w.text()).toContain('发布状态和医学审核状态是两个独立状态')
    expect(w.text()).toContain('发布状态：已发布')
    expect(w.text()).toContain('医学审核：未审核')
    expect(w.text()).toContain('临床思维没有已发布题目的专题：神经')
    expect(w.text()).toContain('不代表已对照考纲')
    expect(w.text()).toContain('SC-01')
    expect(w.text()).toContain('SC-03')
    expect(w.text()).toContain('待复审')
    expect(w.text()).not.toContain('SC-02')
  })

  it('pulls the requested case out of the paged list', async () => {
    api.listCaseReviews.mockResolvedValue(Array.from({ length: 6 }, (_, i) => item({ caseId: 10 + i, caseCode: `SC-${10 + i}` })))
    const w = mount(MedicalReviewPanel, { attachTo: document.body })
    await flushPromises()
    const scroll = vi.spyOn(HTMLElement.prototype, 'scrollIntoView').mockImplementation(() => {})
    window.dispatchEvent(new CustomEvent('training-review-focus', { detail: { caseId: 15, caseCode: 'SC-15' } }))
    await flushPromises()
    expect(document.getElementById('review-case-15')?.textContent).toContain('正在审核 SC-15')
    expect(w.findAll('.reviews li').some(li => li.text().includes('SC-15'))).toBe(false)
    expect(scroll).toHaveBeenCalled()
    scroll.mockRestore()
    w.unmount()
  })

  it('hides the signature form from the case author', async () => {
    api.listCaseReviews.mockResolvedValue([item({ createdBy: 7 })])
    const w = mount(MedicalReviewPanel)
    await flushPromises()
    expect(w.text()).toContain('不能自己签名')
    expect(w.find('form').exists()).toBe(false)
  })

  it('jumps from a review row to its case details', async () => {
    const card = document.createElement('article')
    card.id = 'training-case-5'
    card.tabIndex = -1
    card.scrollIntoView = vi.fn()
    document.body.appendChild(card)
    const w = mount(MedicalReviewPanel)
    await flushPromises()

    await w.find('.details-button').trigger('click')
    expect(card.scrollIntoView).toHaveBeenCalledWith(expect.objectContaining({ block: 'start' }))
    expect(document.activeElement).toBe(card)
    card.remove()
  })

  it('requires a note when asking for changes, then submits the signed review', async () => {
    api.submitCaseReview.mockResolvedValue(item({ status: 'CHANGES_REQUESTED' }))
    const w = mount(MedicalReviewPanel)
    await flushPromises()
    const row = w.findAll('li')[0]
    await row.find('input[value="CHANGES_REQUESTED"]').setValue(true)
    const submit = row.find('button[type="submit"]')
    expect(submit.attributes('disabled')).toBeDefined()
    await row.find('.note input').setValue('第2阶段检验结果与题干矛盾')
    expect(submit.attributes('disabled')).toBeUndefined()
    await row.find('form').trigger('submit')
    await flushPromises()
    expect(api.submitCaseReview).toHaveBeenCalledWith(5, 'CHANGES_REQUESTED', '第2阶段检验结果与题干矛盾')
    expect(api.fetchReviewCoverage).toHaveBeenCalledTimes(2)
  })
})
