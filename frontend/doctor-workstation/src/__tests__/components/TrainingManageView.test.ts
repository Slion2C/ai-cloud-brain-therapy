import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import type { TrainingTeacherCase } from '@/types/training'

const api = vi.hoisted(() => ({
  listInvites: vi.fn(), listTeacherCases: vi.fn(), updateTeacherCase: vi.fn(), updateCaseAssignments: vi.fn(), createInvite: vi.fn(), updateInvite: vi.fn(),
  createTeacherCase: vi.fn(), createStagedCase: vi.fn(), createLabReadingCase: vi.fn(), downloadTrainingCsv: vi.fn(), aiRateDifficulty: vi.fn(), listTeacherDrafts: vi.fn().mockResolvedValue([]), fetchTeacherCase: vi.fn(),
  updateTeacherStage: vi.fn(),
  listCaseReviews: vi.fn().mockResolvedValue([]), fetchReviewCoverage: vi.fn().mockResolvedValue({ rows: [], gaps: [], published: 0, approved: 0 }),
  submitCaseReview: vi.fn(),
  requestTrainingReview: vi.fn().mockResolvedValue({ notified: false, preferredReviewerName: null }),
  rotateInviteCode: vi.fn(),
}))
vi.mock('@/composables/useTraining', () => api)

import TrainingManageView from '@/views/TrainingManageView.vue'

/** A single-exam draft that is ready to publish: key saved, data source chosen, privacy confirmed. */
const draft = (extra: Partial<TrainingTeacherCase> = {}): TrainingTeacherCase => ({
  id: 9, caseCode: 'EX-CT-09', title: '胸部CT', profile: 'CHEST_CT', category: 'ABNORMAL', scenarioId: null,
  status: 'DRAFT', sourceOrderId: 11, sourceTaskId: 77, sourceVersion: 1, provenance: '院内授权', derivationNote: '', sortOrder: 0,
  sources: [{ ref: 'M1:1', attachmentId: null, page: 1, purpose: 'ORIGINAL_IMAGE', view: '肺窗', organ: '肺' }],
  aiFindings: [{ structure: '右肺', status: 'ABNORMAL', description: '结节', measurement: '', origin: 'MODEL_OBSERVATION', sourceRefs: ['M1:1'], limitation: '' }],
  teacherFindings: [], answerKey: [{ findingIndex: 0, expected: 'ACCEPT', keyReasons: [], note: '' }], disagreementNote: null,
  publishedAt: null, submittedCount: 0, caseType: 'EXAM_FINDINGS', provenanceType: 'AUTHORIZED_DEIDENTIFIED',
  privacyConfirmedAt: '2026-10-01T09:00:00', stages: null, privacyHits: [],
  topic: 'RESPIRATORY', difficulty: 2, difficultyNote: null, difficultyAi: null, difficultyAiReasons: [], difficultyAiAt: null,
  track: 'IMAGING', group: 'CHEST_CT', origin: 'TEACHER', assignedInviteIds: [1], ...extra,
} as TrainingTeacherCase)

async function render(c: TrainingTeacherCase) {
  api.listTeacherCases.mockResolvedValue([c])
  const w = mount(TrainingManageView)
  await flushPromises()
  return w
}
const publishButton = (w: Awaited<ReturnType<typeof render>>) => w.findAll('button').find(b => b.text() === '发布')!

describe('TrainingManageView single-exam publishing', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    sessionStorage.clear()
    api.listInvites.mockResolvedValue([])
    api.listCaseReviews.mockResolvedValue([])
    api.requestTrainingReview.mockResolvedValue({ notified: false, preferredReviewerName: null })
  })

  it('publishes with the status only, so the privacy confirmation stays', async () => {
    const w = await render(draft())
    api.updateTeacherCase.mockResolvedValue(draft({ status: 'PUBLISHED' }))
    expect(publishButton(w).attributes('disabled')).toBeUndefined()
    await publishButton(w).trigger('click')
    await flushPromises()
    expect(api.updateTeacherCase).toHaveBeenCalledTimes(1)
    expect(api.updateTeacherCase).toHaveBeenCalledWith(9, { status: 'PUBLISHED' })
  })

  it('blocks publishing while the answer key has unsaved edits', async () => {
    const w = await render(draft())
    await w.find('input[value="REJECT"]').setValue(true)
    expect(publishButton(w).attributes('disabled')).toBeDefined()
    expect(w.text()).toContain('答案键有未保存的修改，请先保存答案键')
    await publishButton(w).trigger('click')
    expect(api.updateTeacherCase).not.toHaveBeenCalled()

    // Back to the saved choice: nothing left to save.
    await w.find('input[value="ACCEPT"]').setValue(true)
    expect(w.text()).not.toContain('答案键有未保存的修改')
    // The difference note counts as part of the key too.
    await w.find('textarea').setValue('AI 漏看了纵隔')
    expect(w.text()).toContain('答案键有未保存的修改，请先保存答案键')
  })

  it('asks other teachers to review and does not give the author a signature link', async () => {
    api.requestTrainingReview.mockResolvedValue({ notified: true, preferredReviewerName: '刘伟' })
    api.listTeacherCases.mockResolvedValue([draft({ medicalReviewApproved: false })])
    const w = mount(TrainingManageView, { attachTo: document.body })
    await flushPromises()
    expect(w.find('.publish-block a').exists()).toBe(false)
    expect(w.text()).toContain('等待其他临床教师审核，已请刘伟优先审核')
    expect(api.requestTrainingReview).toHaveBeenCalledWith(9)
    w.unmount()
  })

  it('removes the continue-editing action after the case is published', async () => {
    api.listTeacherDrafts.mockResolvedValue([{ id: 9, caseCode: 'EX-CT-09', title: '胸部CT' }])
    api.listTeacherCases.mockResolvedValue([draft()])
    api.updateTeacherCase.mockResolvedValue(draft({ status: 'PUBLISHED' }))
    const w = mount(TrainingManageView, { attachTo: document.body })
    await flushPromises()
    expect(w.text()).toContain('继续修改 EX-CT-09')
    await publishButton(w).trigger('click')
    await flushPromises()
    expect(w.text()).not.toContain('继续修改 EX-CT-09')
    expect(w.get('.live-cards').text()).toContain('EX-CT-09')
    w.unmount()
  })

  it('shows published cases in the live list and keeps drafts separate', async () => {
    api.listTeacherCases.mockResolvedValue([
      draft({ id: 72, caseCode: 'REAL-5', title: '已上线题', status: 'PUBLISHED', assignedInviteIds: [1] }),
      draft({ id: 73, caseCode: 'REAL-6', title: '草稿题' }),
    ])
    api.listInvites.mockResolvedValue([{ id: 1, label: 'AIC 医生实训演示场', maxUses: 40, usedCount: 2, expiresAt: '2030-01-01T00:00:00', enabled: true, createdAt: '', code: null }])
    const w = mount(TrainingManageView)
    await flushPromises()
    const live = w.get('.live-cards').text()
    expect(live).toContain('REAL-5')
    expect(live).toContain('AIC 医生实训演示场')
    expect(live).not.toContain('REAL-6')
    expect(w.get('article.case').text()).toContain('REAL-6')
    expect(w.text()).not.toContain('继续修改 REAL-5')
  })

  it('does not keep a published case on the draft banner', async () => {
    api.listTeacherDrafts.mockResolvedValue([{ id: 9, caseCode: 'EX-CT-09', title: '胸部CT' }])
    const w = await render(draft({ status: 'PUBLISHED' }))
    expect(w.text()).not.toContain('继续修改 EX-CT-09')
    expect(w.get('.live-cards').text()).toContain('EX-CT-09')
  })

  it('requires a teacher case to be assigned to at least one session', async () => {
    const w = await render(draft({ assignedInviteIds: [] }))
    expect(publishButton(w).attributes('disabled')).toBeDefined()
    expect(w.text()).toContain('发布前：请先分配至少一个实训场次')
  })

  it('saves the selected session assignment for the case author', async () => {
    api.listInvites.mockResolvedValue([{ id: 1, label: '第一场', maxUses: 20, usedCount: 0, expiresAt: '2030-01-01T00:00:00', enabled: true, createdAt: '', code: null }])
    const w = await render(draft({ assignedInviteIds: [] }))
    api.updateCaseAssignments.mockResolvedValue(draft({ assignedInviteIds: [1] }))
    await w.find('.assignment-option input').setValue(true)
    await flushPromises()
    expect(api.updateCaseAssignments).toHaveBeenCalledWith(9, [1])
  })

  it('lets an old draft without a data source type pick one', async () => {
    const w = await render(draft({ provenanceType: null, privacyConfirmedAt: null }))
    expect(w.text()).toContain('发布前：请先选择数据来源类型')
    const select = w.find('.privacy select')
    expect(select.exists()).toBe(true)
    api.updateTeacherCase.mockResolvedValue(draft({ provenanceType: 'PUBLIC_DATASET', privacyConfirmedAt: null }))
    await select.setValue('PUBLIC_DATASET')
    await flushPromises()
    expect(api.updateTeacherCase).toHaveBeenCalledWith(9, { provenanceType: 'PUBLIC_DATASET' })
    expect(w.text()).toContain('发布前：请先完成隐私核对')
  })

  it('has no data source select once the case is published', async () => {
    const w = await render(draft({ status: 'PUBLISHED' }))
    expect(w.find('.privacy select').exists()).toBe(false)
  })

  it('keeps case details collapsed until the doctor opens them', async () => {
    const w = await render(draft())
    const details = w.find('details.case-details')
    expect(details.exists()).toBe(true)
    expect((details.element as HTMLDetailsElement).open).toBe(false)
    await details.find('summary').trigger('click')
    expect((details.element as HTMLDetailsElement).open).toBe(true)
  })

  it('paginates the case list', async () => {
    const cases = Array.from({ length: 6 }, (_, i) => draft({ id: 20 + i, caseCode: `EX-CT-${20 + i}` }))
    api.listTeacherCases.mockResolvedValue(cases)
    const w = mount(TrainingManageView)
    await flushPromises()
    expect(w.findAll('article.case')).toHaveLength(5)
    expect(w.find('.case-pagination').text()).toContain('第 1 / 2 页')
    await w.find('.case-pagination button:last-child').trigger('click')
    expect(w.findAll('article.case')).toHaveLength(1)
    expect(w.find('article.case').text()).toContain('EX-CT-25')
  })

  it('adds a session from the published list and assigns it to a live case', async () => {
    api.listInvites.mockResolvedValue([{ id: 2, label: '已有场', maxUses: 40, usedCount: 1, expiresAt: '2030-01-01T00:00:00', enabled: true, createdAt: '', code: null }])
    api.listTeacherCases.mockResolvedValue([draft({ id: 72, caseCode: 'REAL-5', title: '已上线题', status: 'PUBLISHED', assignedInviteIds: [2] })])
    api.createInvite.mockResolvedValue({ id: 8, label: '下午场', maxUses: 40, usedCount: 0, expiresAt: '2030-01-01T00:00:00', enabled: true, createdAt: '', code: 'NEWCODE' })
    api.updateCaseAssignments.mockResolvedValue(draft({ id: 72, caseCode: 'REAL-5', status: 'PUBLISHED', assignedInviteIds: [2, 8] }))
    const w = mount(TrainingManageView)
    await flushPromises()
    const form = w.get('form.session-create')
    await form.find('input').setValue('下午场')
    await form.trigger('submit')
    await flushPromises()
    expect(api.createInvite).toHaveBeenCalledWith(expect.objectContaining({ label: '下午场' }))
    expect(w.text()).toContain('NEWCODE')
    const boxes = w.get('.live-cards').findAll('.assignment-option input')
    await boxes[0].setValue(true)
    await flushPromises()
    expect(api.updateCaseAssignments).toHaveBeenCalledWith(72, [2, 8])
  })

  it('opens a session registration link under that session', async () => {
    api.listInvites.mockResolvedValue([{ id: 2, label: '第三次', maxUses: 40, usedCount: 0, expiresAt: '2030-01-01T00:00:00', enabled: true, createdAt: '', code: 'THIRD-CODE' }])
    api.listTeacherCases.mockResolvedValue([draft({ id: 72, caseCode: 'REAL-5', title: '已上线题', status: 'PUBLISHED', assignedInviteIds: [2] })])
    const w = mount(TrainingManageView)
    await flushPromises()
    await w.get('.session-code-btn').trigger('click')
    const share = w.get('.invite-share')
    expect(share.text()).toContain('THIRD-CODE')
    expect(share.text()).toContain('第三次')
    expect((share.get('input').element as HTMLInputElement).value).toContain('invite=THIRD-CODE')
  })

  it('shows a student registration link after creating an invite', async () => {
    api.listTeacherCases.mockResolvedValue([])
    api.listInvites.mockResolvedValue([])
    api.createInvite.mockResolvedValue({
      id: 4, label: '第一场', maxUses: 20, usedCount: 0,
      expiresAt: '2030-01-01T00:00:00', enabled: true, createdAt: '', code: 'DEMO1-TRAIN',
    })
    const w = mount(TrainingManageView)
    await flushPromises()

    const form = w.find('form.inline')
    await form.findAll('input')[0].setValue('第一场')
    await form.trigger('submit')
    await flushPromises()

    expect(api.createInvite).toHaveBeenCalledWith(expect.objectContaining({ label: '第一场' }))
    expect(w.find('.code-once').text()).toContain('DEMO1-TRAIN')
    expect((w.find('input[aria-label="学生注册链接"]').element as HTMLInputElement).value)
      .toContain('/student-register/DEMO1-TRAIN?invite=DEMO1-TRAIN')
  })
})
