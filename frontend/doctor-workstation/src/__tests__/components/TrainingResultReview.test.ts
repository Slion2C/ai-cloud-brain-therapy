import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import TrainingResultReview from '@/components/training/TrainingResultReview.vue'
import TextDifference from '@/components/training/TextDifference.vue'
import { quoteHighlights, textDifference } from '@/utils/trainingTextDiff'
import type { ResultReview, ReviewAxisCode } from '@/types/training'

const api = vi.hoisted(() => ({ fetchResultReview: vi.fn(), generateResultReview: vi.fn() }))
vi.mock('@/composables/useTraining', () => api)
const sources: ResultReview['sources'] = [
  { id: 'S3', kind: 'STUDENT', label: '学生结果解读原文', text: '白细胞12.8，因此已确诊感染。无需排除低血糖。' },
  { id: 'T1N', kind: 'TEACHER', label: '教师判断依据与说明原文', text: '白细胞异常不能单独确诊感染；需排除低血糖。' },
]
function reviewed(): ResultReview {
  return { sources, generatedAt: '2026-10-16T14:00:00', assessment: 'UNSCORABLE', review: {
    overview: '你把非特异性线索直接当作了确诊依据，请补充鉴别诊断。',
    axes: (['EVIDENCE', 'INTERPRETATION', 'DIFFERENTIAL', 'PLAN'] as ReviewAxisCode[]).map((code, i) => ({
      code, status: i === 0 ? 'MATCH' : i === 1 ? 'DIFFERENCE' : i === 2 ? 'MISSING' : 'UNSCORABLE',
      studentSummary: i === 1 ? '以白细胞异常直接确诊感染' : '学生原文中的判断摘要',
      teacherSummary: i === 1 ? '教师强调证据不足' : '教师原文中的依据摘要',
      feedback: i === 1 ? '白细胞异常缺乏特异性，不能直接确诊感染。' : '请对照原文核对该项依据。',
      quotes: [{ sourceId: 'S3', text: '因此已确诊感染' }, { sourceId: 'T1N', text: '不能单独确诊感染' }],
    })),
    flow: {
      nodes: [
        { id: 's1', side: 'STUDENT', axis: 'EVIDENCE', sourceId: 'S3', quote: '白细胞12.8' },
        { id: 's2', side: 'STUDENT', axis: 'INTERPRETATION', sourceId: 'S3', quote: '因此已确诊感染' },
        { id: 's3', side: 'STUDENT', axis: 'PLAN', sourceId: 'S3', quote: '无需排除低血糖' },
        { id: 't1', side: 'TEACHER', axis: 'EVIDENCE', sourceId: 'T1N', quote: '白细胞异常不能单独确诊感染' },
      ],
      edges: [{ from: 's1', to: 's2', relation: 'INTERPRETS', sourceId: 'S3', quote: '白细胞12.8，因此已确诊感染' }],
    },
  } }
}

describe('TrainingResultReview', () => {
  beforeEach(() => { vi.resetAllMocks() })
  it('shows only quoted flow nodes and explicit relation links alongside cited review feedback', async () => {
    api.fetchResultReview.mockResolvedValue({ ...reviewed(), review: null })
    api.generateResultReview.mockResolvedValue(reviewed())
    const wrapper = mount(TrainingResultReview, { props: { caseId: 72 } })
    await flushPromises()
    expect(api.generateResultReview).toHaveBeenCalledWith(72)
    expect(wrapper.findAll('.path-row')).toHaveLength(0)
    expect(wrapper.findAll('.path-node')).toHaveLength(4)
    expect(wrapper.findAll('.flow-link')).toHaveLength(1)
    expect(wrapper.findAll('.path-node.difference')).toHaveLength(1)
    expect(wrapper.findAll('.flow-lane')[1].findAll('.difference, .flagged')).toHaveLength(0)
    expect(wrapper.text()).toContain('关系依据：白细胞12.8，因此已确诊感染')
    expect(wrapper.find('.axis-detail.difference').text()).toContain('缺乏特异性')
    expect(wrapper.find('.original-source mark').text()).toBe('因此已确诊感染')
    expect(wrapper.text()).toContain('教师尚未填写完整的结果解读原答案')
    await wrapper.findAll('.path-node')[2].trigger('click')
    expect(wrapper.find('.axis-detail.unscorable').text()).toContain('证据不足')
    expect(wrapper.findAll('.original-source mark')).toHaveLength(0)
  })
  it('uses the cached review without calling the model again', async () => {
    api.fetchResultReview.mockResolvedValue(reviewed())
    const wrapper = mount(TrainingResultReview, { props: { caseId: 72 } })
    await flushPromises()
    expect(api.generateResultReview).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('AI 教学复盘 · 待教师确认')
  })
  it('keeps missing points out of red text and never invents nodes or arrows for empty extraction', async () => {
    const result = reviewed()
    result.review!.flow = { nodes: [], edges: [] }
    api.fetchResultReview.mockResolvedValue(result)
    const wrapper = mount(TrainingResultReview, { props: { caseId: 72 } })
    await flushPromises()
    expect(wrapper.findAll('.path-node, .flow-link')).toHaveLength(0)
    expect(wrapper.findAll('.flow-empty')).toHaveLength(2)
    await wrapper.findAll('.axis-tabs button')[2].trigger('click')
    expect(wrapper.findAll('.original-source mark.flagged')).toHaveLength(0)
    expect(wrapper.findAll('.original-source mark.reference')).toHaveLength(1)
  })
  it('marks only the cited interpretation step when an evaluator quotes the entire student answer', async () => {
    const result = reviewed()
    result.review!.axes[1].quotes[0].text = sources[0].text
    api.fetchResultReview.mockResolvedValue(result)
    const wrapper = mount(TrainingResultReview, { props: { caseId: 72 } })
    await flushPromises()
    const marks = wrapper.findAll('mark.flagged').map(mark => mark.text())
    expect(marks.length).toBeGreaterThan(0)
    expect(marks.every(text => text === '因此已确诊感染')).toBe(true)
    expect(marks.join('')).not.toContain('12.8')
  })
  it('keeps teacher originals visible if generation fails and allows retry', async () => {
    api.fetchResultReview.mockResolvedValue({ ...reviewed(), review: null })
    api.generateResultReview.mockRejectedValueOnce(new Error('AI 复盘暂不可用')).mockResolvedValueOnce(reviewed())
    const wrapper = mount(TrainingResultReview, { props: { caseId: 72 } })
    await flushPromises()
    expect(wrapper.find('[role=alert]').text()).toContain('暂不可用')
    expect(wrapper.find('.originals').text()).toContain(sources[1].text)
    await wrapper.find('.review-error button').trigger('click')
    await flushPromises()
    expect(wrapper.findAll('.path-node')).toHaveLength(4)
    expect(wrapper.find('[role=alert]').exists()).toBe(false)
  })
  it('shows wording differences neutrally and safely without marking medical errors', () => {
    const wrapper = mount(TextDifference, { props: { text: '<script>错误</script>确诊脑梗死', other: '考虑脑梗死' } })
    expect(wrapper.find('script').exists()).toBe(false)
    expect(wrapper.find('mark').exists()).toBe(false)
    expect(wrapper.find('.difference-note').text()).toBe('文字不同')
    expect(wrapper.text()).toContain('确诊脑梗死')
    expect(wrapper.text()).toContain('<script>')
    const parts = textDifference('白细胞12.8，脑梗死待证实', '白细胞12.8，已确诊脑梗死')
    expect(parts.filter(p => p.different).map(p => p.text).join('')).toContain('待证实')
    expect(parts.map(p => p.text).join('')).toBe('白细胞12.8，脑梗死待证实')
    expect(quoteHighlights('abcabc', ['abc']).every(p => p.different)).toBe(true)
  })
})
