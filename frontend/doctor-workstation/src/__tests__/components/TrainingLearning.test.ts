import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import type { LearningRevision, ReasoningView } from '@/types/training'

const api = vi.hoisted(() => ({ fetchReasoning: vi.fn(), generateReasoning: vi.fn(), saveReasoning: vi.fn(), fetchLearningRevisions: vi.fn(), saveLearningRevision: vi.fn(), submitLearningRevision: vi.fn(), reviewLearningRevision: vi.fn() }))
vi.mock('@/composables/useTraining', () => api)
vi.mock('element-plus', () => ({ ElMessageBox: { confirm: vi.fn().mockResolvedValue('confirm') } }))
import TrainingReasoningEditor from '@/components/training/TrainingReasoningEditor.vue'
import TrainingLearningRevisions from '@/components/training/TrainingLearningRevisions.vue'

enableAutoUnmount(afterEach)
const summary = '白细胞12.5提示炎症线索，考虑感染可能，但缺乏影像证据，尚不能确诊肺炎。'
const reasoning = (): ReasoningView => ({ sourceHash: 'h1', sources: [
  { id: 'S1', kind: 'STUDENT', label: '初步判断', text: '考虑肺炎' },
  { id: 'S3', kind: 'STUDENT', label: '结果总结', text: summary },
  { id: 'L0', kind: 'CASE', label: '血常规', text: '白细胞12.5' },
], document: { links: [{ diagnosis: '感染', statement: { sourceId: 'S3', text: '考虑感染可能' }, evidence: { sourceId: 'L0', text: '白细胞12.5' }, relation: 'UNCERTAIN' }], changes: [] }, confirmed: false, stale: false, frozen: false, writable: true })
const row = (submitted = false): LearningRevision => ({ id: 100, draftToken: 'token', version: submitted ? 1 : null, summary, changeReason: '补充证据限制', submittedAt: submitted ? '2026-10-17T12:00:00' : null, review: null })
const click = async (wrapper: ReturnType<typeof mount>, text: string) => { await wrapper.findAll('button').find(b => b.text().includes(text))!.trigger('click'); await flushPromises() }

beforeEach(() => {
  vi.clearAllMocks()
  api.fetchReasoning.mockImplementation(async () => reasoning())
  api.generateReasoning.mockImplementation(async () => reasoning())
  api.saveReasoning.mockImplementation(async (_id, _no, input) => ({ ...reasoning(), document: input.document, confirmed: input.confirmed }))
  api.fetchLearningRevisions.mockResolvedValue({ originalSummary: summary, revisions: [] })
  api.saveLearningRevision.mockImplementation(async (_id, input) => ({ ...row(), ...input }))
  api.submitLearningRevision.mockImplementation(async (_id, input) => ({ ...row(true), ...input }))
})

describe('TrainingReasoningEditor', () => {
  it('saves the visible draft before AI extraction and keeps confirmation separate', async () => {
    const prepare = vi.fn().mockResolvedValue(undefined)
    const wrapper = mount(TrainingReasoningEditor, { props: { caseId: 72, stageNo: 3, sourceText: summary, prepare } })
    await flushPromises(); await click(wrapper, '整理我的依据')
    expect(prepare).toHaveBeenCalledOnce(); expect(api.generateReasoning).toHaveBeenCalledWith(72, 3, undefined)
    expect(api.saveReasoning).not.toHaveBeenCalled()
    await click(wrapper, '确认符合我的表达')
    expect(api.saveReasoning).toHaveBeenCalledWith(72, 3, expect.objectContaining({ sourceHash: 'h1', confirmed: true }), undefined)
    expect(wrapper.text()).toContain('已确认表达')
  })
  it('allows correcting and removing extracted relationships and saving drafts', async () => {
    const wrapper = mount(TrainingReasoningEditor, { props: { caseId: 72, stageNo: 3, sourceText: summary } })
    await flushPromises()
    await wrapper.find('.item-head input').setValue('炎症')
    expect(wrapper.emitted('dirty')?.slice(-1)[0]).toEqual([true])
    await click(wrapper, '保存整理草稿')
    expect(api.saveReasoning).toHaveBeenCalledWith(72, 3, expect.objectContaining({ confirmed: false }), undefined)
    await wrapper.get('[aria-label="删除这条关联"]').trigger('click')
    expect(wrapper.text()).toContain('待补充')
  })
  it('requires another check when saving finds changed source text', async () => {
    const wrapper = mount(TrainingReasoningEditor, { props: { caseId: 72, stageNo: 3, sourceText: summary } })
    await flushPromises()
    api.fetchReasoning.mockResolvedValue({ ...reasoning(), sourceHash: 'h2' })
    await wrapper.setProps({ sourceText: summary + '还需复查。' })
    await click(wrapper, '确认符合我的表达')
    expect(api.saveReasoning).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('正文已更新')
    await click(wrapper, '确认符合我的表达')
    expect(api.saveReasoning).toHaveBeenCalledWith(72, 3, expect.objectContaining({ sourceHash: 'h2' }), undefined)
  })
  it('keeps manual editing available after AI failure and never invents missing graph arrows', async () => {
    api.generateReasoning.mockRejectedValue(new Error('AI 整理暂不可用'))
    const wrapper = mount(TrainingReasoningEditor, { props: { caseId: 72, stageNo: 3, sourceText: summary } })
    await flushPromises(); await click(wrapper, '整理我的依据')
    expect(wrapper.text()).toContain('AI 整理暂不可用')
    await click(wrapper, '记录判断变化')
    expect(wrapper.findAll('.change-map .arrow')).toHaveLength(0)
    expect(wrapper.findAll('.change-map .disconnected')).toHaveLength(2)
    expect(wrapper.findAll('button').find(b => b.text().includes('保存整理草稿'))!.attributes('disabled')).toBeUndefined()
  })
  it('displays frozen records as read only and locates graph quotes', async () => {
    const view = reasoning()
    view.document.changes = [{ initial: { sourceId: 'S1', text: '考虑肺炎' }, current: { sourceId: 'S3', text: '尚不能确诊肺炎' }, evidence: [{ sourceId: 'L0', text: '白细胞12.5' }], decision: 'UNCERTAIN', reason: '缺乏影像证据' }]
    api.fetchReasoning.mockResolvedValue({ ...view, frozen: true, writable: false, confirmed: true })
    const wrapper = mount(TrainingReasoningEditor, { props: { caseId: 72, stageNo: 3, sourceText: summary, submitted: true } })
    await flushPromises()
    expect(wrapper.text()).toContain('已随本次作答保存')
    expect(wrapper.findAll('.change-map .arrow')).toHaveLength(2)
    await wrapper.findAll('.change-node')[0]!.trigger('click'); await flushPromises()
    expect(wrapper.get('.located mark').text()).toBe('考虑肺炎')
    expect(wrapper.findAll('button').some(b => b.text().includes('确认符合'))).toBe(false)
  })
})

describe('TrainingLearningRevisions', () => {
  const render = () => mount(TrainingLearningRevisions, { props: { caseId: 72 }, global: { stubs: { TrainingReasoningEditor: true, TrainingResultReview: true } } })
  it('creates an independent draft from the original and submits with a reason', async () => {
    const wrapper = render(); await flushPromises(); await click(wrapper, '从首次答案开始修订')
    expect(api.saveLearningRevision).toHaveBeenCalledWith(72, expect.objectContaining({ summary, changeReason: '' }))
    await wrapper.findAll('textarea')[1]!.setValue('补充检查不足的限制')
    await click(wrapper, '提交学习修订')
    expect(api.submitLearningRevision).toHaveBeenCalledWith(72, expect.objectContaining({ summary, changeReason: '补充检查不足的限制' }))
    expect(wrapper.text()).toContain('修订 1')
    expect(wrapper.findAll('.version-diff section')).toHaveLength(2)
  })
  it('restores a saved draft and keeps submission disabled without its reason', async () => {
    api.fetchLearningRevisions.mockResolvedValue({ originalSummary: summary, revisions: [{ ...row(), changeReason: '' }] })
    const wrapper = render(); await flushPromises(); await click(wrapper, '修订草稿')
    expect((wrapper.findAll('textarea')[0]!.element as HTMLTextAreaElement).value).toBe(summary)
    expect(wrapper.findAll('button').find(b => b.text().includes('提交学习修订'))!.attributes('disabled')).toBeDefined()
  })
  it('preserves edits when saving fails and reports unsaved changes', async () => {
    api.fetchLearningRevisions.mockResolvedValue({ originalSummary: summary, revisions: [row()] })
    const wrapper = render(); await flushPromises(); await click(wrapper, '修订草稿')
    await wrapper.findAll('textarea')[0]!.setValue(summary + '还需补充病程。')
    api.saveLearningRevision.mockRejectedValue(new Error('网络暂不可用'))
    await click(wrapper, '保存修订草稿')
    expect(wrapper.text()).toContain('网络暂不可用')
    expect((wrapper.findAll('textarea')[0]!.element as HTMLTextAreaElement).value).toContain('补充病程')
    expect(wrapper.emitted('dirty')?.slice(-1)[0]).toEqual([true])
  })
  it('switches submitted versions without changing original text and keeps text differences neutral', async () => {
    api.fetchLearningRevisions.mockResolvedValue({ originalSummary: summary, revisions: [{ ...row(true), summary: summary + '下一步核对影像。' }] })
    const wrapper = render(); await flushPromises(); await click(wrapper, '修订 1')
    expect(wrapper.get('.version-diff .added').text()).toContain('下一步核对影像')
    expect(wrapper.find('.version-diff .flagged').exists()).toBe(false)
    await click(wrapper, '首次提交')
    expect(wrapper.get('.original-text').text()).toBe(summary)
  })
  it('requests review only for the selected submitted revision and preserves it after failure', async () => {
    api.fetchLearningRevisions.mockResolvedValue({ originalSummary: summary, revisions: [row(true)] })
    api.reviewLearningRevision.mockRejectedValue(new Error('AI 复评暂不可用'))
    const wrapper = render(); await flushPromises(); await click(wrapper, '修订 1'); await click(wrapper, '生成修订复评')
    expect(api.reviewLearningRevision).toHaveBeenCalledWith(72, 100)
    expect(wrapper.text()).toContain('AI 复评暂不可用')
    expect(wrapper.get('.change-reason').text()).toContain('补充证据限制')
  })
})
