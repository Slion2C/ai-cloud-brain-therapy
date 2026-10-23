import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import TeacherPublishedCases from '@/components/training/TeacherPublishedCases.vue'
import type { TrainingCaseSummary } from '@/types/training'

const item = (id: number, extra: Partial<TrainingCaseSummary> = {}): TrainingCaseSummary => ({
  id, caseCode: `S-${id}`, title: `学生题目${id}`, profile: 'CHEST_CT', category: 'ABNORMAL', findingCount: 2,
  attemptStatus: 'NOT_STARTED', submittedAt: null, caseType: 'STAGED', currentStage: 0, topic: null,
  difficulty: 3, scoreRate: null, points: null, track: 'CLINICAL', group: 'FEVER', origin: 'TEACHER',
  provenanceType: 'AUTHORIZED_DEIDENTIFIED', publishedAt: '2026-09-01T10:00:00', fresh: false, ...extra,
})
function render(cases: TrainingCaseSummary[]) {
  return mount(TeacherPublishedCases, { props: { cases, loading: false, error: '' },
    global: { stubs: { RouterLink: { props: ['to'], template: '<a :href="to"><slot /></a>' } } } })
}
const codes = (w: ReturnType<typeof render>) => w.findAll('.case-card .code').map(c => c.text())

describe('TeacherPublishedCases', () => {
  it('has no filters for a single case', () => {
    const w = render([item(1)])
    expect(w.find('.filters').exists()).toBe(false)
    expect(codes(w)).toEqual(['S-1'])
  })

  it('shows six cards first and adds six more on request', async () => {
    const w = render(Array.from({ length: 14 }, (_, i) => item(i + 1)))
    expect(codes(w)).toHaveLength(6)
    expect(w.find('[aria-live=polite]').text()).toBe('显示 6 / 14 题')
    await w.find('.more button').trigger('click')
    expect(codes(w)).toHaveLength(12)
    expect(w.find('.more button').text()).toBe('显示更多（还有 2 题）')
    await w.find('.more button').trigger('click')
    expect(codes(w)).toHaveLength(14)
    expect(w.find('.more').exists()).toBe(false)
  })

  it('filters by type and attempt status, resets paging and can clear the filters', async () => {
    const cases = [
      ...Array.from({ length: 8 }, (_, i) => item(i + 1, { caseType: 'LAB_READING', profile: 'LAB' })),
      item(20, { attemptStatus: 'SUBMITTED' }), item(21, { attemptStatus: 'IN_PROGRESS' }), item(22, { attemptStatus: null }),
    ]
    const w = render(cases)
    const [type, status] = w.findAll('.filters select')
    // Each select sits inside its label, so screen readers announce 题型 / 作答状态.
    expect(w.findAll('.filters label').map(l => l.find('select').exists() && l.text().split(/\s/)[0])).toEqual(['题型', '作答状态'])

    await w.find('.more button').trigger('click')
    expect(codes(w)).toHaveLength(11)
    await type.setValue('LAB_READING')
    expect(codes(w)).toHaveLength(6)                     // paging starts over
    expect(w.find('[aria-live=polite]').text()).toBe('显示 6 / 8 题')

    await type.setValue('STAGED')
    expect(codes(w)).toEqual(['S-20', 'S-21', 'S-22'])
    await status.setValue('NOT_STARTED')
    expect(codes(w)).toEqual(['S-22'])                    // no attempt counts as not started
    await status.setValue('SUBMITTED')
    expect(codes(w)).toEqual(['S-20'])

    await type.setValue('EXAM_FINDINGS')
    expect(w.text()).toContain('没有符合筛选条件的病例')
    await w.find('button.link').trigger('click')
    expect(codes(w)).toHaveLength(6)
    expect((type.element as HTMLSelectElement).value).toBe('')
    expect((status.element as HTMLSelectElement).value).toBe('')
  })
})
