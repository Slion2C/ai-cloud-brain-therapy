import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import type { LeaderCase, Leaderboard, TrainingCaseSummary } from '@/types/training'

const api = vi.hoisted(() => ({ fetchLeaderboard: vi.fn(), listTrainingCases: vi.fn(), fetchStudyReport: vi.fn(), generateStudyReport: vi.fn() }))
const nav = vi.hoisted(() => ({ query: {} as Record<string, string>, replace: vi.fn() }))
vi.mock('@/composables/useTraining', () => api)
vi.mock('vue-router', () => ({ useRoute: () => ({ query: nav.query }), useRouter: () => ({ replace: nav.replace }) }))

import TrainingListView from '@/views/TrainingListView.vue'

const leader = (id: number, difficulty: number | null, extra: Partial<LeaderCase> = {}): LeaderCase => ({
  id, caseCode: `C-${id}`, title: `题目${id}`, caseType: 'STAGED', difficulty, challengers: 1, avgRate: null,
  myStatus: 'NOT_STARTED', myRate: null, myPoints: null, maxPoints: (difficulty ?? 0) * 20,
  origin: 'LIBRARY', publishedAt: '2026-09-01T10:00:00', fresh: false, topic: null, provenanceType: null, ...extra,
})
const studentCase = (id: number, extra: Partial<TrainingCaseSummary> = {}): TrainingCaseSummary => ({
  id, caseCode: `S-${id}`, title: `学生题目${id}`, profile: 'CHEST_CT', category: 'ABNORMAL', findingCount: 2,
  attemptStatus: 'NOT_STARTED', submittedAt: null, caseType: 'STAGED', currentStage: 0, topic: null,
  difficulty: 3, scoreRate: null, points: null, track: 'CLINICAL', group: 'FEVER', origin: 'TEACHER',
  provenanceType: 'AUTHORIZED_DEIDENTIFIED', publishedAt: '2026-09-01T10:00:00', fresh: false, ...extra,
})
const board = (): Leaderboard => ({
  track: null, group: null,
  me: { rank: 2, points: 60, solved: 1, avgRate: 0.75 },
  tracks: [
    { track: 'CLINICAL', label: '临床思维', groups: [
      { group: 'URINE', label: '排尿与口渴异常', cases: [leader(2, 1, { provenanceType: 'FICTIONAL' })] },
      { group: 'FATIGUE', label: '乏力', cases: [
        leader(4, 3, { origin: 'TEACHER', fresh: true, provenanceType: 'AUTHORIZED_DEIDENTIFIED' }),
        leader(3, 4, { myStatus: 'SUBMITTED', myRate: 0.75, myPoints: 60, challengers: 3, avgRate: 0.5, topic: 'HEMATOLOGY' }),
      ] },
    ] },
    { track: 'IMAGING', label: '影像识别', groups: [] },
    { track: 'ECG', label: '心电图判读', groups: [] },
    { track: 'LAB', label: '检验判读', groups: [
      { group: 'CBC', label: '血常规', cases: [leader(7, 1, { caseType: 'LAB_READING' })] },
    ] },
  ],
  ranking: [
    { rank: 1, studentId: 'S07', points: 80, solved: 1, avgRate: 1, me: false },
    { rank: 2, studentId: 'S05', points: 60, solved: 1, avgRate: 0.75, me: true },
  ],
})

/** Rows in the (first copy of the) scrolling body; the pinned row and the duplicated loop copy are excluded. */
const bodyRows = (w: ReturnType<typeof render>) => w.findAll('.viewport [role=row]').filter(r => !r.element.closest('.copy'))
const many = (n: number, meAt: number) => Array.from({ length: n }, (_, i) => ({ rank: i + 1, studentId: `同学${i + 1}`, points: 100 - i, solved: 1, avgRate: 0.5, me: i + 1 === meAt }))
function render() { return mount(TrainingListView, { global: { stubs: { RouterLink: { props: ['to'], template: '<a :href="to"><slot /></a>' } } } }) }

describe('TrainingListView', () => {
  beforeEach(() => {
    vi.clearAllMocks(); nav.query = {}
    api.fetchLeaderboard.mockImplementation(async () => board())
    api.listTrainingCases.mockResolvedValue([])
    api.fetchStudyReport.mockResolvedValue({
      stats: { submitted: 1, avgRate: 0.75, groups: [], missedQuestionCategories: [], missedQuestions: [], missedOrders: [], labErrors: [], findingWrongAccept: 0, findingWrongReject: 0 },
      recommendations: [], content: null, generatedAt: null, generatedAtSubmitted: 0, canGenerate: false, blockedReason: '至少提交 3 道题后才能生成学习报告',
    })
  })

  it('shows only teacher published authorized de-identified cases in publication order', async () => {
    api.listTrainingCases.mockResolvedValue([
      studentCase(20, { publishedAt: '2026-09-30T10:00:00', caseType: 'LAB_READING', profile: 'LAB' }),
      studentCase(19, { publishedAt: '2026-09-01T10:00:00' }),
      studentCase(18, { origin: 'TEACHER', provenanceType: 'FICTIONAL' }),
      studentCase(17, { origin: 'LIBRARY' }),
      studentCase(16, { origin: 'TEACHER', provenanceType: null }),
    ])
    const w = render()
    await flushPromises()

    const section = w.find('.teacher-cases')
    expect(section.find('.count').text()).toBe('2 题')
    expect(section.findAll('.case-card').map(card => card.find('.code').text())).toEqual(['S-20', 'S-19'])
    expect(section.findAll('.case-card').map(card => card.attributes('href'))).toEqual(['/training/lab/20', '/training/staged/19'])
    expect(section.text()).toContain('检验报告')
    expect(section.text()).toContain('分阶段病例')
    expect(section.text()).not.toContain('学生题目18')
    expect(section.text()).not.toContain('学生题目17')
    expect(section.text()).toContain('未开始')
  })

  it('keeps the ordinary training page usable when the teacher case request fails and retries independently', async () => {
    api.listTrainingCases.mockRejectedValueOnce(new Error('老师病例服务暂不可用'))
    const w = render()
    await flushPromises()
    expect(w.find('.teacher-cases [role=alert]').text()).toContain('老师病例服务暂不可用')
    expect(w.find('[role=tablist]').exists()).toBe(true)

    api.listTrainingCases.mockResolvedValueOnce([studentCase(21, { attemptStatus: 'SUBMITTED', points: 54 })])
    await w.find('.teacher-cases button').trigger('click')
    await flushPromises()
    expect(w.find('.teacher-cases .case-card').text()).toContain('已完成')
    expect(w.find('.teacher-cases .case-card').text()).toContain('54 分')
  })

  it('shows my standing and the clinical cases grouped by chief complaint', async () => {
    const w = render()
    await flushPromises()
    expect(w.find('.teacher-cases').text()).toContain('暂时没有老师发布的真实脱敏病例')
    expect(w.find('.me').text()).toContain('60')
    expect(w.find('.me').text()).toContain('2 / 2')
    expect(w.find('.me').text()).toContain('/ 4 题')
    expect(w.findAll('[role=tab]').map(t => t.text())).toEqual(['临床思维3', '影像识别0', '心电图判读0', '检验判读1'])
    expect(w.findAll('.group h3').map(h => h.text())).toEqual(['排尿与口渴异常 1 题', '乏力 2 题'])
    const fatigue = w.findAll('.group')[1]
    expect(fatigue.findAll('[role=img]').map(s => s.attributes('aria-label'))).toEqual(['难度 3 星', '难度 4 星'])
    expect(fatigue.text()).toContain('60 / 80 分')
    expect(fatigue.text()).toContain('平均得分率 50%')
    expect(fatigue.find('a').attributes('href')).toBe('/training/staged/4')
    expect(fatigue.findAll('.tag').map(t => t.text())).toEqual(['导师新题', '基础题库'])
    // Each card names its data source; a case without one shows nothing extra.
    expect(w.findAll('.card .meta').filter(m => m.text().includes('人完成')).map(m => m.text().split(' · ').slice(0, 2).join(' · ')))
      .toEqual(['分阶段病例 · 虚构患者', '分阶段病例 · 已授权脱敏病例', '分阶段病例 · 3 人完成'])
    // The organ system only shows on the case this student already submitted.
    expect(w.findAll('.card').map(c => c.text().includes('所属系统'))).toEqual([false, false, true])
    expect(fatigue.text()).toContain('所属系统：血液')
    // The trap category never reaches the student list.
    expect(w.text()).not.toMatch(/异常：|低质量|来源冲突/)
  })

  it('opens a track from the query and links lab cases to the reading view', async () => {
    nav.query = { tab: 'LAB' }
    const w = render()
    await flushPromises()
    expect(w.find('[role=tab][aria-selected=true]').text()).toContain('检验判读')
    expect(w.find('.group h3').text()).toBe('血常规 1 题')
    expect(w.find('.card').attributes('href')).toBe('/training/lab/7')
    expect(w.text()).toContain('检验报告')
  })

  it('shows an empty track without failing', async () => {
    nav.query = { tab: 'ECG' }
    const w = render()
    await flushPromises()
    expect(w.text()).toContain('这个专栏还没有已发布的题目')
  })

  it('opens the board from the query, highlights my row and narrows by track and group', async () => {
    nav.query = { tab: 'board' }
    const w = render()
    await flushPromises()
    const rows = bodyRows(w)
    expect(rows.map(r => r.findAll('[role=cell]')[1].text())).toEqual(['S07', 'S05（我）'])
    expect(rows[1].classes()).toContain('me')
    expect(rows[1].attributes('aria-current')).toBe('true')

    api.fetchLeaderboard.mockImplementation(async (t?: string, g?: string | null) => t === 'CLINICAL'
      ? { ...board(), ranking: [{ rank: 1, studentId: g ? 'S10' : 'S09', points: 30, solved: 1, avgRate: 0.5, me: false }] } : board())
    await w.find('select').setValue('CLINICAL')
    await flushPromises()
    expect(api.fetchLeaderboard).toHaveBeenLastCalledWith('CLINICAL', null)
    expect(bodyRows(w).map(r => r.findAll('[role=cell]')[1].text())).toEqual(['S09'])

    const groupSelect = w.findAll('select')[1]
    expect(groupSelect.findAll('option').map(o => o.text())).toEqual(['全部分组', '排尿与口渴异常', '乏力'])
    await groupSelect.setValue('FATIGUE')
    await flushPromises()
    expect(api.fetchLeaderboard).toHaveBeenLastCalledWith('CLINICAL', 'FATIGUE')
    expect(bodyRows(w).map(r => r.findAll('[role=cell]')[1].text())).toEqual(['S10'])
  })

  it('shows the display ID under the 学生ID header and keeps a short board static', async () => {
    nav.query = { tab: 'board' }
    const w = render()
    await flushPromises()
    expect(w.findAll('[role=columnheader]').map(h => h.text())).toEqual(['名次', '学生ID', '积分', '完成题数', '平均得分率'])
    expect(w.find('.track').classes()).not.toContain('rolling')
    expect(w.find('.pinned').exists()).toBe(false)
    expect(w.find('.roll-bar').exists()).toBe(false)
  })

  it('loops a long board with my row pinned, and pauses on request', async () => {
    nav.query = { tab: 'board' }
    api.fetchLeaderboard.mockImplementation(async () => ({ ...board(), ranking: many(12, 10) }))
    const w = render()
    await flushPromises()
    const pinned = w.find('.pinned [role=row]')
    expect(pinned.text()).toContain('同学10（我）')
    expect(pinned.attributes('aria-current')).toBe('true')
    expect(w.find('.track').classes()).toContain('rolling')
    // The loop duplicates the rows; the copy is hidden from assistive tech and carries no aria-current.
    expect(bodyRows(w)).toHaveLength(12)
    expect(w.find('.copy').attributes('aria-hidden')).toBe('true')
    expect(w.findAll('[aria-current=true]')).toHaveLength(2)
    expect(w.find('.viewport').attributes('tabindex')).toBe('0')

    const toggle = w.find('.roll-toggle')
    expect(toggle.attributes('aria-pressed')).toBe('false')
    await toggle.trigger('click')
    expect(toggle.attributes('aria-pressed')).toBe('true')
    expect(w.find('.track').classes()).not.toContain('rolling')
    expect(w.find('.copy').exists()).toBe(false)
    expect(w.find('.viewport').classes()).toContain('manual')
  })

  it('never rolls under prefers-reduced-motion', async () => {
    nav.query = { tab: 'board' }
    const mm = vi.fn(() => ({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() }))
    vi.stubGlobal('matchMedia', mm)
    try {
      api.fetchLeaderboard.mockImplementation(async () => ({ ...board(), ranking: many(12, 3) }))
      const w = render()
      await flushPromises()
      expect(mm).toHaveBeenCalledWith('(prefers-reduced-motion: reduce)')
      expect(w.find('.track').classes()).not.toContain('rolling')
      expect(w.find('.roll-toggle').exists()).toBe(false)
      expect(w.find('.viewport').classes()).toContain('manual')
      expect(w.find('.pinned').text()).toContain('同学3（我）')
    } finally { vi.unstubAllGlobals() }
  })

  it('switches tracks and keeps the choice in the URL', async () => {
    const w = render()
    await flushPromises()
    await w.findAll('[role=tab]')[3].trigger('click')
    expect(nav.replace).toHaveBeenCalledWith({ query: { tab: 'LAB' } })
    expect(w.find('[role=tab][aria-selected=true]').text()).toContain('检验判读')
    expect(w.find('.card').attributes('href')).toBe('/training/lab/7')
    await w.findAll('[role=tab]')[0].trigger('click')
    expect(nav.replace).toHaveBeenLastCalledWith({ query: {} })
  })

  it('shows the board and the report as their own pages without the track tabs', async () => {
    nav.query = { tab: 'board' }
    const board = render()
    await flushPromises()
    expect(board.find('[role=tablist]').exists()).toBe(false)
    expect(board.find('.teacher-cases').exists()).toBe(false)
    expect(board.find('h2').text()).toBe('排行榜')
    expect(board.find('[role=table].ranking').exists()).toBe(true)
    expect(api.fetchStudyReport).not.toHaveBeenCalled()
    expect(api.listTrainingCases).not.toHaveBeenCalled()

    nav.query = { tab: 'report' }
    const w = render()
    await flushPromises()
    expect(w.find('h2').text()).toBe('学习报告')
    expect(api.fetchStudyReport).toHaveBeenCalledTimes(1)
    expect(api.listTrainingCases).not.toHaveBeenCalled()
    expect(w.find('#panel-report').text()).toContain('至少提交 3 道题后才能生成学习报告')
  })

  it('loads the case list once, even when it is empty, and never twice at the same time', async () => {
    nav.query = {}
    const w = render()
    await flushPromises()
    expect(api.listTrainingCases).toHaveBeenCalledTimes(1)
    // Switching tracks does not refetch an empty list.
    await w.findAll('[role=tab]')[3].trigger('click')
    await w.findAll('[role=tab]')[0].trigger('click')
    await flushPromises()
    expect(api.listTrainingCases).toHaveBeenCalledTimes(1)

    // While a refresh is running the button is disabled and a second load does nothing.
    let finish: (v: unknown) => void = () => {}
    api.listTrainingCases.mockImplementationOnce(() => new Promise(r => { finish = r }))
    const refresh = w.find('button.refresh')
    await refresh.trigger('click')
    expect(refresh.attributes('disabled')).toBeDefined()
    await refresh.trigger('click')
    expect(api.listTrainingCases).toHaveBeenCalledTimes(2)
    expect(api.fetchLeaderboard).toHaveBeenCalledTimes(2)
    finish([])
    await flushPromises()
    expect(refresh.attributes('disabled')).toBeUndefined()
  })
})
