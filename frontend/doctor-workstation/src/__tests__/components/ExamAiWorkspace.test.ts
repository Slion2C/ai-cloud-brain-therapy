import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest'
import { mount, flushPromises } from '@vue/test-utils'
import ExamAiWorkspace from '@/components/exam/ExamAiWorkspace.vue'
import { examAiRequest } from '@/api/client'
import type { AnalysisData, ExamAiTask, ReportData } from '@/types/examAi'
import type { ExamAttachmentItem } from '@/types'
vi.mock('@/api/client', () => ({ examAiRequest: vi.fn() }))
const finding = { structure: '脑', status: 'NOT_EVALUABLE', description: '所选切片显示受限', measurement: '', origin: 'DOCTOR', sourceRefs: [], limitation: '仅一张切片' }
function task(confirmed = false): ExamAiTask { return { id: 1, orderId: 8, kind: 'ANALYSIS', profile: 'HEAD_CT', status: 'SUCCEEDED', parentId: null, confirmedVersion: confirmed ? 1 : 0, selections: [], scope: '一张切片', clinicalContext: '', result: { sources: [], analysis: { findings: [finding], qualityIssues: ['覆盖受限'], missingInformation: [] } }, confirmedFindings: confirmed ? [finding] : [], error: null } }
const wrappers: ReturnType<typeof mount>[] = []
const render = () => { const wrapper = mount(ExamAiWorkspace, { props: { orderId: 8, profile: 'HEAD_CT', attachments: [] }, global: { stubs: { 'el-dialog': true } } }); wrappers.push(wrapper); return wrapper }
beforeEach(() => vi.resetAllMocks())
afterEach(() => { wrappers.splice(0).forEach(w => w.unmount()); vi.useRealTimers() })
describe('exam review workflow', () => {
  it('starts recognition with selected attachments without a doctor-written scope or prompt', async () => {
    vi.mocked(examAiRequest).mockResolvedValueOnce([]).mockResolvedValueOnce({ ...task(), status: 'PENDING', result: null })
    const w = render(); await flushPromises()
    await w.setProps({ attachments: [{ id: 9, originalName: 'scan.png', mimeType: 'image/png' } as ExamAttachmentItem] })
    expect(w.text()).not.toContain('本次检查范围、资料缺口与必要信息')
    const analyze=w.findAll('button').find(b=>b.text()==='识别选中资料')!
    expect(analyze.attributes('disabled')).toBeUndefined()
    await analyze.trigger('click'); await flushPromises()
    expect(examAiRequest).toHaveBeenLastCalledWith(8,'analysis',{
      selections:[{attachmentId:9,purpose:'ORIGINAL_IMAGE',view:'未知窗',organ:'',pages:[]}],clinicalContext:''
    })
  })
  it('blocks report generation until explicit physician confirmation', async () => {
    vi.mocked(examAiRequest).mockResolvedValue([task()])
    const w = render(); await flushPromises()
    const generate = w.findAll('button').find(b => b.text().includes('根据确认所见'))!
    expect(generate.attributes('disabled')).toBeDefined()
    vi.mocked(examAiRequest).mockResolvedValueOnce(task(true))
    await w.findAll('button').find(b => b.text() === '确认以上所见')!.trigger('click'); await flushPromises()
    expect(examAiRequest).toHaveBeenCalledWith(8, 'tasks/1/confirm', { version: 0, findings: [finding] })
    expect(generate.attributes('disabled')).toBeUndefined()
  })
  it('revokes confirmation and adoption when a finding changes', async () => {
    vi.mocked(examAiRequest).mockResolvedValueOnce([task(true)]).mockResolvedValueOnce({ ...task(), confirmedVersion: 2 })
    const w = render(); await flushPromises()
    await w.find('.finding textarea').setValue('医生更正的所见'); await flushPromises()
    expect(w.emitted('invalidated')).toHaveLength(1)
    expect(examAiRequest).toHaveBeenCalledWith(8, 'tasks/1/review-edit', {})
    expect(w.findAll('button').find(b => b.text().includes('根据确认所见'))!.attributes('disabled')).toBeDefined()
  })
  it('shows API failure without producing a simulated normal report', async () => {
    vi.mocked(examAiRequest).mockRejectedValue(new Error('模型配置错误'))
    const w = render(); await flushPromises()
    expect(w.text()).toContain('模型配置错误'); expect(w.find('.report').exists()).toBe(false)
    expect(w.emitted('adopted')).toBeUndefined()
  })
  it('shows report loading immediately and throughout polling, then clears it on failure', async () => {
    vi.useFakeTimers()
    let resolveRequest!: (value: ExamAiTask) => void
    const pending: ExamAiTask = { ...task(true), id: 2, kind: 'REPORT', parentId: 1, status: 'PENDING', result: null }
    vi.mocked(examAiRequest).mockResolvedValueOnce([task(true)])
      .mockImplementationOnce(() => new Promise(resolve => { resolveRequest = resolve }))
      .mockResolvedValueOnce({ ...pending, status: 'RUNNING' })
      .mockResolvedValueOnce({ ...pending, status: 'FAILED', error: '模型请求超时，可手工填写' })
    const w = render(); await flushPromises()
    await w.findAll('button').find(b => b.text().includes('根据确认所见'))!.trigger('click'); await flushPromises()
    expect(w.find('[role="status"]').text()).toContain('正在生成报告草稿')
    expect(w.find('[role="status"] .loading-spinner').exists()).toBe(true)
    resolveRequest(pending); await flushPromises()
    await vi.advanceTimersByTimeAsync(2000)
    expect(w.find('[role="status"]').text()).toContain('正在生成报告草稿')
    await vi.advanceTimersByTimeAsync(2000)
    expect(w.find('[role="status"]').exists()).toBe(false)
    expect(w.find('[role="alert"]').text()).toContain('模型请求超时')
    expect(w.find('.report').exists()).toBe(false)
    expect(w.findAll('button').find(b => b.text().includes('根据确认所见'))!.attributes('disabled')).toBeUndefined()
  })
  it('shows analysis loading for a restored running task and removes it on completion', async () => {
    vi.useFakeTimers()
    vi.mocked(examAiRequest).mockResolvedValueOnce([{ ...task(), status: 'RUNNING', result: null }]).mockResolvedValueOnce(task())
    const w = render(); await flushPromises()
    expect(w.find('[role="status"]').text()).toContain('正在处理检查资料')
    expect(w.find('[role="status"] .loading-spinner').exists()).toBe(true)
    await vi.advanceTimersByTimeAsync(2000)
    expect(w.find('[role="status"]').exists()).toBe(false)
    expect(w.find('.finding textarea').element).toHaveProperty('value', finding.description)
  })
  it('shows received token progress while running but no findings until the validated result arrives', async () => {
    vi.useFakeTimers()
    const progress = { phase: '识别中（3 批并行）', receivedTokens: 128, batchesDone: 1, batchesTotal: 3, elapsedSeconds: 9 }
    vi.mocked(examAiRequest).mockResolvedValueOnce([{ ...task(), status: 'RUNNING', result: null, progress }]).mockResolvedValueOnce(task())
    const w = render(); await flushPromises()
    const status = w.find('[role="status"]').text()
    expect(status).toContain('识别中（3 批并行）')
    expect(status).toContain('已接收 128 个 token')
    expect(status).toContain('已完成 1/3 批')
    expect(status).toContain('已等待 9 秒')
    expect(w.find('.finding').exists()).toBe(false)
    await vi.advanceTimersByTimeAsync(2000)
    expect(w.find('[role="status"]').exists()).toBe(false)
    expect(w.find('.finding textarea').element).toHaveProperty('value', finding.description)
  })
  it('preserves edits across finding pages and confirms the entire set', async () => {
    const second = { ...finding, structure: '脑室', description: '第二条待核对' }
    const analysis = task(); (analysis.result as AnalysisData).analysis.findings = [finding, second]
    vi.mocked(examAiRequest).mockResolvedValueOnce([analysis]).mockResolvedValueOnce(analysis).mockResolvedValueOnce(task(true))
    const w = render(); await flushPromises()
    expect(w.findAll('.finding')).toHaveLength(1)
    expect(w.get('[aria-label="上一条所见"]').attributes('disabled')).toBeDefined()
    await w.get('.finding textarea').setValue('第一页已更正'); await flushPromises()
    await w.get('[aria-label="下一条所见"]').trigger('click')
    expect(w.get('[aria-label="下一条所见"]').attributes('disabled')).toBeDefined()
    await w.get('.finding textarea').setValue('第二页已更正')
    await w.get('[aria-label="上一条所见"]').trigger('click')
    expect(w.get('.finding textarea').element).toHaveProperty('value', '第一页已更正')
    await w.findAll('button').find(b => b.text() === '确认以上所见')!.trigger('click'); await flushPromises()
    expect(examAiRequest).toHaveBeenLastCalledWith(8, 'tasks/1/confirm', { version: 0, findings: [{ ...finding, description: '第一页已更正' }, { ...second, description: '第二页已更正' }] })
  })
  it('opens newly added findings and keeps a valid page after deleting the last finding', async () => {
    vi.mocked(examAiRequest).mockResolvedValueOnce([task()]).mockResolvedValue(task())
    const w = render(); await flushPromises()
    await w.findAll('button').find(b => b.text() === '补充医生所见')!.trigger('click'); await flushPromises()
    expect(w.get('[aria-label="候选所见翻页"]').text()).toContain('所见 2 / 2')
    expect(w.get('.finding textarea').element).toHaveProperty('value', '')
    await w.findAll('button').find(b => b.text() === '删除此项')!.trigger('click')
    expect(w.get('[aria-label="候选所见翻页"]').text()).toContain('所见 1 / 1')
    await w.findAll('button').find(b => b.text() === '删除此项')!.trigger('click')
    expect(w.find('[aria-label="候选所见翻页"]').exists()).toBe(false)
    expect(w.findAll('button').find(b => b.text() === '确认以上所见')!.attributes('disabled')).toBeDefined()
  })
  it('pages through the full long report and citations while adopting the complete report', async () => {
    const report: ReportData = { findings: '较长的所见。'.repeat(500), impression: '提示内容', recommendations: '建议内容', limitations: '局限性内容', ragStatus: 'HYBRID', citations: [{ chunkId: 9, title: '规范', version: 'v1', excerpt: '完整引用原文。'.repeat(200), source: 'https://example.com/guideline' }] }
    const draft: ExamAiTask = { ...task(true), id: 2, kind: 'REPORT', parentId: 1, result: report }
    vi.mocked(examAiRequest).mockResolvedValueOnce([task(true), draft]).mockResolvedValueOnce({ ...draft, status: 'ADOPTED' })
    const w = render(); await flushPromises()
    expect(w.get('.report-scroll').text()).toContain(report.findings)
    expect(w.get('[aria-label="上一页草稿"]').attributes('disabled')).toBeDefined()
    for (const expected of [report.impression, report.recommendations, report.limitations, report.citations[0]!.excerpt]) {
      await w.get('[aria-label="下一页草稿"]').trigger('click')
      expect(w.get('.report-scroll').text()).toContain(expected)
      expect(w.findAll('.report-scroll')).toHaveLength(1)
    }
    expect(w.get('.report-scroll a').attributes('href')).toBe(report.citations[0]!.source)
    expect(w.get('[aria-label="下一页草稿"]').attributes('disabled')).toBeDefined()
    await w.get('[aria-label="上一页草稿"]').trigger('click')
    expect(w.get('.report-scroll').text()).toContain(report.limitations)
    await w.findAll('button').find(b => b.text() === '采用草稿到报告')!.trigger('click'); await flushPromises()
    expect(w.emitted('adopted')?.[0]).toEqual([2, report])
  })
})
