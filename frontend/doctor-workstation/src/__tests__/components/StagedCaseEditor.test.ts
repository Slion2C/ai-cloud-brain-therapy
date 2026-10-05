import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { stagedMock } from '@/api/trainingStagedMock'
import { resetTrainingMock } from '@/api/trainingMock'

const api = vi.hoisted(() => ({
  generateTrainingAiDraft: vi.fn(), applyTrainingAiDraft: vi.fn(), updateTeacherStage: vi.fn(), updateTeacherCase: vi.fn(),
}))
vi.mock('@/composables/useTraining', () => api)

import StagedCaseEditor from '@/components/training/StagedCaseEditor.vue'

describe('StagedCaseEditor AI first-pass', () => {
  beforeEach(() => {
    vi.clearAllMocks(); resetTrainingMock()
    stagedMock.createFromRegistration({ registrationId: 9, caseCode: 'SC-AI-1', title: '真实脱敏病例', provenanceType: 'AUTHORIZED_DEIDENTIFIED' })
    api.generateTrainingAiDraft.mockResolvedValue(stagedMock.aiDraft())
    api.applyTrainingAiDraft.mockImplementation(async (_id: number, draft: any) => stagedMock.applyAiDraft(draft))
  })

  it('generates a reviewable draft and applies it without publishing', async () => {
    const c = { ...stagedMock.teacherCase(), provenanceType: 'AUTHORIZED_DEIDENTIFIED' as const }
    const saved = vi.fn()
    const run = async (task: () => Promise<void>) => task()
    const w = mount(StagedCaseEditor, { props: { c, busy: false, run }, onSaved: saved })
    await w.get('button').trigger('click')
    await flushPromises()
    expect(api.generateTrainingAiDraft).toHaveBeenCalledWith(2)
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
})
