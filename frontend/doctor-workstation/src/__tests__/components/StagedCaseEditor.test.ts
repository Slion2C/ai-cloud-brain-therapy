import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { stagedMock } from '@/api/trainingStagedMock'
import { resetTrainingMock } from '@/api/trainingMock'

const api = vi.hoisted(() => ({
  generateTrainingAiDraft: vi.fn(), applyTrainingAiDraft: vi.fn(), fillTrainingLabPanel: vi.fn(), updateTeacherStage: vi.fn(), updateTeacherCase: vi.fn(),
}))
vi.mock('@/composables/useTraining', () => api)

import StagedCaseEditor from '@/components/training/StagedCaseEditor.vue'

describe('StagedCaseEditor AI first-pass', () => {
  beforeEach(() => {
    vi.clearAllMocks(); sessionStorage.clear(); resetTrainingMock()
    stagedMock.createFromRegistration({ registrationId: 9, caseCode: 'SC-AI-1', title: '真实脱敏病例', provenanceType: 'AUTHORIZED_DEIDENTIFIED' })
    api.generateTrainingAiDraft.mockResolvedValue(stagedMock.aiDraft())
    api.applyTrainingAiDraft.mockImplementation(async (_id: number, draft: any) => stagedMock.applyAiDraft(draft))
  })

  it('generates a reviewable draft and applies it without publishing', async () => {
    const c = { ...stagedMock.teacherCase(), provenanceType: 'AUTHORIZED_DEIDENTIFIED' as const }
    const saved = vi.fn()
    const run = async (task: () => Promise<void>) => task()
    const w = mount(StagedCaseEditor, { props: { c, busy: false, run }, onSaved: saved })
    await w.findAll('button').find(b => b.text() === '生成 AI 草案')!.trigger('click')
    await flushPromises()
    expect(api.generateTrainingAiDraft).toHaveBeenCalledWith(2)
    const impression = w.findAll('label').find(label => label.text().includes('教师的初步判断'))!.find('input')
    expect((impression.element as HTMLInputElement).value).toBe('社区获得性肺炎')
    expect(w.text()).toContain('医生发布前复核清单')
    expect(w.text()).toContain('需要重新申请授权')

    for (const input of w.findAll('.checklist input')) await input.setValue(true)
    await flushPromises()
    await w.findAll('button').find(b => b.text() === '采纳草案并进入医生复核')!.trigger('click')
    await flushPromises()
    expect(api.applyTrainingAiDraft).toHaveBeenCalledWith(2, expect.objectContaining({ modelUsed: true }))
    expect(w.emitted('saved')).toHaveLength(1)
    expect(stagedMock.teacherCase().status).toBe('DRAFT')
  })

  it('allows draft doctors to fill both triage summaries', async () => {
    const c = { ...stagedMock.teacherCase(), status: 'DRAFT' as const }
    api.updateTeacherStage.mockResolvedValue(c)
    const run = async (task: () => Promise<void>) => task()
    const w = mount(StagedCaseEditor, { props: { c, busy: false, run } })
    const triage = w.findAll('label').find(label => label.text().includes('AI 分诊摘要'))!.find('textarea')
    const teaching = w.findAll('label').find(label => label.text().includes('脱敏问诊摘要'))!.find('textarea')
    expect(triage.attributes('disabled')).toBeUndefined()
    expect(teaching.attributes('disabled')).toBeUndefined()
    await triage.setValue('建议优先评估呼吸道症状')
    await teaching.setValue('已去除身份信息的问诊摘要')
    await w.findAll('button').find(button => button.text() === '保存阶段 1')!.trigger('click')
    await flushPromises()
    expect(api.updateTeacherStage).toHaveBeenCalledWith(2, 1, expect.objectContaining({
      content: expect.objectContaining({ triageSummary: '建议优先评估呼吸道症状', teachingSummary: '已去除身份信息的问诊摘要' }),
    }))
  })

  it('explains why published cases cannot edit the summaries', () => {
    const c = { ...stagedMock.teacherCase(), status: 'PUBLISHED' as const }
    const run = async (task: () => Promise<void>) => task()
    const w = mount(StagedCaseEditor, { props: { c, busy: false, run } })
    expect(w.text()).toContain('当前案例不是草稿，问诊内容已锁定')
    const triage = w.findAll('label').find(label => label.text().includes('AI 分诊摘要'))!.find('textarea')
    expect(triage.element.closest('fieldset')?.hasAttribute('disabled')).toBe(true)
  })
})
