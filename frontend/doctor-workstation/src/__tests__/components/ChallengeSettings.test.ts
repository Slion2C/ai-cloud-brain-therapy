import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import type { TrainingTeacherCase } from '@/types/training'

const api = vi.hoisted(() => ({ aiRateDifficulty: vi.fn(), updateTeacherCase: vi.fn() }))
vi.mock('@/composables/useTraining', () => api)

import ChallengeSettings from '@/components/training/ChallengeSettings.vue'

const base = { id: 2, caseCode: 'SC-X', topic: 'HEMATOLOGY', difficulty: 2, difficultyNote: null, difficultyAi: null,
  difficultyAiReasons: [], difficultyAiAt: null, submittedCount: 0 } as unknown as TrainingTeacherCase
const run = async (task: () => Promise<void>) => { await task() }

function render(c: TrainingTeacherCase) {
  const w = mount(ChallengeSettings, { props: { c, busy: false, run } })
  // Mirror the parent: a saved case replaces the prop.
  w.vm.$.emit = ((name: string, next: TrainingTeacherCase) => { if (name === 'saved') void w.setProps({ c: next }) }) as never
  return w
}
const button = (w: ReturnType<typeof render>, text: string) => w.findAll('button').find(b => b.text() === text)!

describe('ChallengeSettings', () => {
  beforeEach(() => vi.clearAllMocks())

  it('fills topic, group, stars and the note from AI assessment', async () => {
    api.aiRateDifficulty.mockResolvedValue({
      ...base, topic: 'NEURO', group: 'HEADACHE', track: 'CLINICAL', difficulty: 4, difficultyNote: '关键线索需主动问出',
      difficultyAi: 4, difficultyAiReasons: ['关键线索需主动问出'], difficultyAiAt: '2026-09-29T10:00:00',
    })
    const w = render({ ...base, track: 'CLINICAL' } as TrainingTeacherCase)
    await button(w, 'AI 评估').trigger('click')
    await flushPromises()
    expect(w.find('[role=status]').text()).toContain('已填入专题、分组、星级和难度说明')
    expect(w.find('[role=status] [role=img]').attributes('aria-label')).toBe('难度 4 星')
    const selects = w.findAll('select')
    expect((selects[0].element as HTMLSelectElement).value).toBe('NEURO')
    expect((selects[1].element as HTMLSelectElement).value).toBe('4')
    expect((selects[2].element as HTMLSelectElement).value).toBe('HEADACHE')
    expect((w.find('.note input').element as HTMLInputElement).value).toBe('关键线索需主动问出')
  })

  it('locks the stars and the AI button once students submitted, but still saves the topic alone', async () => {
    const w = render({ ...base, submittedCount: 3 })
    expect(w.findAll('select')[1].attributes('disabled')).toBeDefined()
    expect(button(w, 'AI 评估').attributes('disabled')).toBeDefined()
    expect(w.text()).toContain('星级已锁定')
    await w.findAll('select')[0].setValue('GENERAL')
    api.updateTeacherCase.mockResolvedValue({ ...base, topic: 'GENERAL', submittedCount: 3 })
    await button(w, '保存挑战设置').trigger('click')
    expect(api.updateTeacherCase).toHaveBeenCalledWith(2, { topic: 'GENERAL' })
  })
})
