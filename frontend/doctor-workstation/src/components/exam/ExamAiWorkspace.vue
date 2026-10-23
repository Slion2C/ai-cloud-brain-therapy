<template>
  <section class="exam-ai" aria-label="检查资料识别与报告草稿">
    <h3>1 · 识别检查资料</h3>
    <p class="muted">自动按检查类型识别，优先提取异常及关键所见。仅分析选中资料；单次最多 24 张图片／PDF 页面。</p>
    <p v-if="!profile" class="warning">本项目尚未配置检查类型，可手工完成。</p>
    <fieldset :disabled="busy" class="source-fields">
      <label>补充临床事实（选填）
        <textarea v-model="context" rows="2" placeholder="仅补充已知症状、病史或申请器官；无需填写识别要求" @input="sourcesChanged" />
      </label>
      <article v-for="(row, index) in rows" :key="row.attachmentId" class="source-row">
        <div class="row-heading">
          <label><input v-model="row.selected" type="checkbox" @change="sourcesChanged" /> {{ name(row.attachmentId) }}</label>
          <button type="button" :disabled="index === 0" @click="move(index, -1)" aria-label="向前排序">↑</button>
          <button type="button" :disabled="index === rows.length - 1" @click="move(index, 1)" aria-label="向后排序">↓</button>
          <button type="button" @click="preview(row.attachmentId, 1)">逐页预览</button>
        </div>
        <div v-if="row.selected" class="metadata">
          <label>资料用途<select v-model="row.purpose" @change="sourcesChanged"><option value="ORIGINAL_IMAGE">原始检查图像</option><option value="EXISTING_REPORT">已有报告（文字引用）</option></select></label>
          <label v-if="profile === 'HEAD_CT' || profile === 'CHEST_CT'">窗位<select v-model="row.view" @change="sourcesChanged"><option value="未知窗">未知窗</option><option v-for="w in windows" :key="w">{{ w }}</option></select></label>
          <label v-else>切面／记录信息（选填）<input v-model="row.view" placeholder="自动识别，可补充已知信息" @input="sourcesChanged" /></label>
          <label v-if="profile === 'ABDOMINAL_US'">器官（选填）<input v-model="row.organ" placeholder="自动识别，可补充已知器官" @input="sourcesChanged" /></label>
          <label v-if="isPdf(row.attachmentId)">页码（按输入顺序；空为全部）<input v-model="row.pageText" placeholder="如 1,3,5-7" @input="sourcesChanged" /></label>
        </div>
      </article>
      <button type="button" class="btn btn-outline progress-button" :disabled="!profile || !rows.some(r => r.selected) || busy" @click="analyze"><span v-if="analyzing" class="loading-spinner" aria-hidden="true" />{{ analyzing ? '正在识别资料…' : '识别选中资料' }}</button>
    </fieldset>
    <div v-if="busy && !generating" class="processing-status" role="status" aria-live="polite"><span class="loading-spinner" aria-hidden="true" /><div><strong>{{ processingLabel }}</strong><p v-if="progressText">{{ progressText }}</p><p>结果通过完整校验后才会显示，可继续手工录入报告。</p></div></div>
    <p v-if="error" class="warning" role="alert">{{ error }}</p>
    <template v-if="analysis?.status === 'SUCCEEDED'">
      <div class="quality"><strong>资料质量与待补信息</strong><ul><li v-for="text in issues" :key="text">{{ text }}</li></ul></div>
      <EvidenceGateBadge :summary="data?.analysis.evidenceSummary" :claims="data?.analysis.claims" :model-used="true" />
      <p class="muted">逐条核对部位、侧别、数值与来源。修改内容将撤销确认并使旧草稿失效。</p>
      <fieldset :disabled="busy">
        <div v-if="findings.length" class="paged-panel">
        <div :key="findingIndex" class="finding-scroll" role="region" aria-label="当前候选所见" tabindex="0">
        <article v-for="f in visibleFindings" :key="findingIndex" class="finding">
          <div class="metadata">
            <label>结构／部位／候选病灶组<input v-model="f.structure" @input="reviewChanged" /></label>
            <label>资料评价<select v-model="f.status" @change="reviewChanged"><option value="ABNORMAL">可见异常</option><option value="NORMAL_VISIBLE">可见范围未见异常</option><option value="NOT_EVALUABLE">无法评价／未提供</option></select></label>
          </div>
          <label>观察描述<textarea v-model="f.description" rows="2" @input="reviewChanged" /></label>
          <label>可靠读取或医生确认的数值与单位<input v-model="f.measurement" placeholder="无可靠依据时留空" @input="reviewChanged" /></label>
          <label>内容来源<select v-model="f.origin" @change="reviewChanged"><option value="MODEL_OBSERVATION">模型图像观察</option><option value="DEVICE_TEXT">设备打印参数</option><option value="EXISTING_REPORT">已有报告文字</option><option value="DOCTOR">医生录入／更正</option></select></label>
          <label>附件来源（可多选）<select v-model="f.sourceRefs" multiple @change="reviewChanged"><option v-for="s in sources" :key="s.ref" :value="s.ref">{{ name(s.attachmentId) }} · 第 {{ s.page }} 页</option></select></label>
          <div class="source-links"><button v-for="ref in f.sourceRefs" :key="ref" type="button" @click="previewRef(ref)">{{ ref }} 查看原图</button></div>
          <label>无法判断的原因／局限性<input v-model="f.limitation" @input="reviewChanged" /></label>
          <template v-if="profile === 'CHEST_CT' && f.status === 'ABNORMAL'">
            <label class="lesion-toggle"><input type="checkbox" :checked="!!f.lesion3d" @change="toggleLesion3d(f)" /> 发布到患者端 3D 病灶视图</label>
            <div v-if="f.lesion3d" class="lesion-fields">
              <p class="field-hint">仅填写已由医生在影像资料中核对的位置。坐标范围为 -1 到 1：x 右到左、y 足到头、z 背到前。</p>
              <label>病灶编号<input v-model="f.lesion3d.lesionId" maxlength="64" @input="reviewChanged" /></label>
              <label>器官<input v-model="f.lesion3d.organ" maxlength="64" placeholder="LUNG" @input="reviewChanged" /></label>
              <label>侧别<select v-model="f.lesion3d.side" @change="reviewChanged"><option value="LEFT">左</option><option value="RIGHT">右</option><option value="MIDLINE">中线</option></select></label>
              <label>解剖位置<input v-model="f.lesion3d.positionLabel" maxlength="160" placeholder="如：左肺上叶" @input="reviewChanged" /></label>
              <label>最大径等测量文字<input v-model="f.lesion3d.measurementText" maxlength="500" placeholder="如：最大径约 7 mm" @input="reviewChanged" /></label>
              <label>医生说明<input v-model="f.lesion3d.doctorNote" maxlength="2000" @input="reviewChanged" /></label>
              <div class="coordinate-fields"><label>x<input v-model.number="f.lesion3d.coordinates.x" type="number" min="-1" max="1" step="0.01" @input="reviewChanged" /></label><label>y<input v-model.number="f.lesion3d.coordinates.y" type="number" min="-1" max="1" step="0.01" @input="reviewChanged" /></label><label>z<input v-model.number="f.lesion3d.coordinates.z" type="number" min="-1" max="1" step="0.01" @input="reviewChanged" /></label></div>
            </div>
          </template>
          <button type="button" @click="removeFinding">删除此项</button>
        </article>
        </div>
        <nav class="page-controls" aria-label="候选所见翻页">
          <button type="button" :disabled="findingIndex === 0" @click="findingIndex--" aria-label="上一条所见">← 上一条</button>
          <span aria-live="polite">所见 {{ findingIndex + 1 }} / {{ findings.length }}</span>
          <button type="button" :disabled="findingIndex >= findings.length - 1" @click="findingIndex++" aria-label="下一条所见">下一条 →</button>
        </nav>
        </div>
        <p class="muted">确认将保存全部 {{ findings.length }} 条所见，请逐条核对。</p>
        <div class="actions"><button type="button" @click="addFinding">补充医生所见</button><button type="button" class="btn btn-primary" :disabled="!findings.length" @click="confirm">{{ confirmed ? '重新确认所见' : '确认以上所见' }}</button></div>
      </fieldset>
    </template>
    <h3>2 · 生成报告草稿</h3>
    <p class="muted">知识仅作解释依据；患者事实来自已确认的本次所见。</p>
    <p class="muted">需要规范建议时，请补充一条“规范适用条件”所见，来源选“医生录入／更正”，逐项记录已核对的规范名称和适用条件。胸部结节需包含年龄、风险因素、大小和类型；未核对完整时不生成额外建议。</p>
    <button type="button" class="btn btn-outline progress-button" :disabled="!confirmed || busy" @click="generate"><span v-if="generating" class="loading-spinner" aria-hidden="true" />{{ generating ? '正在生成报告草稿…' : '根据确认所见生成草稿' }}</button>
    <div v-if="generating" class="processing-status" role="status" aria-live="polite"><span class="loading-spinner" aria-hidden="true" /><div><strong>正在生成报告草稿</strong><p>正在检索依据并整理已确认所见，请稍候。可继续手工录入报告。</p></div></div>
    <div v-if="report" class="report">
      <p class="rag-status">{{ ragLabel }}</p>
      <EvidenceGateBadge :summary="report.evidenceSummary" :claims="report.claims" />
      <div class="paged-panel">
        <div :key="reportIndex" class="report-scroll" role="region" :aria-label="currentReportPage?.label" tabindex="0">
          <template v-if="currentReportPage"><strong>{{ currentReportPage.label }}</strong><p class="pre">{{ currentReportPage.text || '无' }}</p>
            <template v-if="currentReportPage.citation"><p>{{ currentReportPage.citation.title }} · {{ currentReportPage.citation.version }}</p><a v-if="/^https?:\/\//.test(currentReportPage.citation.source)" :href="currentReportPage.citation.source" target="_blank" rel="noopener noreferrer">{{ currentReportPage.citation.source }}</a><p v-else>{{ currentReportPage.citation.source }}</p></template>
          </template>
        </div>
        <nav class="page-controls" aria-label="报告草稿翻页">
          <button type="button" :disabled="reportIndex === 0" @click="reportIndex--" aria-label="上一页草稿">← 上一页</button>
          <span aria-live="polite">{{ currentReportPage?.label }} · {{ reportIndex + 1 }} / {{ reportPages.length }}</span>
          <button type="button" :disabled="reportIndex >= reportPages.length - 1" @click="reportIndex++" aria-label="下一页草稿">下一页 →</button>
        </nav>
      </div>
      <div class="actions"><button type="button" class="btn btn-primary" :disabled="busy || draft?.status === 'STALE'" @click="adopt">采用草稿到报告</button><button type="button" @click="discard">忽略草稿，手工填写</button></div>
      <p class="muted">采用的是完整草稿，包含所有分页内容；采用后仍需编辑核对，最终由医生提交。</p>
    </div>
    <el-dialog v-model="previewOpen" title="检查资料原页" width="90%" append-to-body>
      <template v-if="pagePreview"><div class="actions"><button :disabled="pagePreview.page <= 1" @click="preview(previewId, pagePreview.page - 1)">上一页</button><span>第 {{ pagePreview.page }} / {{ pagePreview.pageCount }} 页</span><button :disabled="pagePreview.page >= pagePreview.pageCount" @click="preview(previewId, pagePreview.page + 1)">下一页</button></div><div class="page-image"><img :src="pagePreview.dataUrl" alt="检查资料原页，保持原始比例" /></div><details v-if="pagePreview.extractedText"><summary>此页提取文字（需核对）</summary><pre>{{ pagePreview.extractedText }}</pre></details></template>
    </el-dialog>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount, ref, watch } from 'vue'
import { examAiRequest } from '@/api/client'
import EvidenceGateBadge from '@/components/EvidenceGateBadge.vue'
import type { ExamAttachmentItem } from '@/types'
import type { AnalysisData, ExamAiTask, ExamPreview, Finding, ReportData, Selection } from '@/types/examAi'
const props = defineProps<{ orderId: number; profile?: string; attachments: ExamAttachmentItem[] }>()
const emit = defineEmits<{ adopted: [id: number, report: ReportData]; invalidated: [] }>()
type Row = Selection & { selected: boolean; pageText: string }
const rows = ref<Row[]>([]), context = ref(''), error = ref(''), working = ref(false)
const analysis = ref<ExamAiTask>(), draft = ref<ExamAiTask>(), findings = ref<Finding[]>([]), dirty = ref(false)
const previewOpen = ref(false), pagePreview = ref<ExamPreview>(), previewId = ref(0)
const operation = ref(''), findingIndex = ref(0), reportIndex = ref(0)
let revision = 0
let timer: ReturnType<typeof setTimeout> | undefined, alive = true, invalidation: Promise<void> = Promise.resolve()
const active = computed(() => [analysis.value, draft.value].find(t => t && ['PENDING', 'RUNNING'].includes(t.status)))
const busy = computed(() => working.value || !!active.value)
const analyzing = computed(() => operation.value === 'ANALYSIS' || active.value?.kind === 'ANALYSIS')
const generating = computed(() => operation.value === 'REPORT' || active.value?.kind === 'REPORT')
const processingLabel = computed(() => analyzing.value ? (progress.value?.phase || '正在处理检查资料') : operation.value || '正在加载检查资料')
const progress = computed(() => analyzing.value && active.value?.kind === 'ANALYSIS' ? active.value.progress : null)
const progressText = computed(() => {
  const p = progress.value
  if (!p) return ''
  const batches = p.batchesTotal > 1 ? ` · 已完成 ${p.batchesDone}/${p.batchesTotal} 批` : ''
  return `已接收 ${p.receivedTokens} 个 token${batches} · 已等待 ${p.elapsedSeconds} 秒`
})
const confirmed = computed(() => analysis.value?.status === 'SUCCEEDED' && analysis.value.confirmedFindings.length > 0 && !dirty.value)
const data = computed(() => analysis.value?.result as AnalysisData | null)
const sources = computed(() => data.value?.sources || [])
const issues = computed(() => [...(data.value?.analysis.qualityIssues || []), ...(data.value?.analysis.missingInformation || [])])
const report = computed(() => draft.value && ['SUCCEEDED', 'ADOPTED'].includes(draft.value.status) ? draft.value.result as ReportData : null)
const reportSections = computed(() => report.value ? [{ label: '所见', text: report.value.findings }, { label: '提示', text: report.value.impression }, { label: '建议', text: report.value.recommendations }, { label: '资料范围与局限性', text: report.value.limitations }] : [])
type ReportPage = { label: string; text: string; citation?: ReportData['citations'][number] }
const reportPages = computed<ReportPage[]>(() => [...reportSections.value, ...(report.value?.citations || []).map((citation, index) => ({ label: `引用依据 ${index + 1}`, text: citation.excerpt, citation }))])
const currentReportPage = computed(() => reportPages.value[reportIndex.value])
const visibleFindings = computed(() => findings.value.slice(findingIndex.value, findingIndex.value + 1))
watch(() => findings.value.length, length => { findingIndex.value = Math.min(findingIndex.value, Math.max(0, length - 1)) })
watch(report, () => { reportIndex.value = 0 })
const ragLabel = computed(() => ({ HYBRID: '语义与关键词检索', KEYWORD_ONLY: '仅关键词检索（向量检索不可用）', NO_MATCH: '无匹配知识依据', DISABLED: '知识检索未启用', UNAVAILABLE: '知识检索不可用' }[report.value?.ragStatus || ''] || '无匹配知识依据'))
const windows = computed(() => props.profile === 'HEAD_CT' ? ['脑窗', '骨窗'] : ['肺窗', '纵隔窗'])
const name = (id: number) => props.attachments.find(a => a.id === id)?.originalName || `附件 ${id}`
const isPdf = (id: number) => props.attachments.find(a => a.id === id)?.mimeType === 'application/pdf'
function syncRows() { const ids = new Set(props.attachments.map(a => a.id)); rows.value = rows.value.filter(r => ids.has(r.attachmentId)); for (const a of props.attachments) if (!rows.value.some(r => r.attachmentId === a.id)) rows.value.push({ attachmentId: a.id, selected: !analysis.value, purpose: 'ORIGINAL_IMAGE', view: '未知窗', organ: '', pages: [], pageText: '' }) }
watch(() => props.attachments.map(a => `${a.id}:${a.confirmedAt}`).join(','), (next, previous) => { syncRows(); if (previous && next !== previous && analysis.value) sourcesChanged() }, { immediate: true })
function clone<T>(value: T): T { return JSON.parse(JSON.stringify(value)) }
function api<T>(route: string, body?: unknown) { return examAiRequest<T>(props.orderId, route, body) }
async function action(fn: () => Promise<void>, label = '正在保存操作') { working.value = true; operation.value = label; error.value = ''; try { await invalidation; await fn() } catch (e) { error.value = e instanceof Error ? e.message : '处理失败，可继续手工录入' } finally { working.value = false; operation.value = '' } }
function sourcesChanged() { revision++; emit('invalidated'); dirty.value = true; if (!analysis.value && !draft.value) return; analysis.value = undefined; draft.value = undefined; invalidation = invalidation.then(() => api<void>('invalidate', {})).catch(e => { error.value = e.message; throw e }); void invalidation.catch(() => {}) }
function reviewChanged() { emit('invalidated'); if (dirty.value) return; dirty.value = true; draft.value = undefined; const id = analysis.value?.id; if (id) { invalidation = invalidation.then(async () => { const t = await api<ExamAiTask>(`tasks/${id}/review-edit`, {}); if (analysis.value?.id === id) analysis.value = t }).catch(e => { error.value = e.message; throw e }); void invalidation.catch(() => {}) } }
function move(index: number, offset: number) { const item = rows.value.splice(index, 1)[0]; if (item) rows.value.splice(index + offset, 0, item); sourcesChanged() }
function pages(text: string): number[] { if (!text.trim()) return []; const out: number[] = []; for (const token of text.split(/[,，\s]+/).filter(Boolean)) { const m = /^(\d+)(?:-(\d+))?$/.exec(token); if (!m) throw new Error('页码格式应为 1,3,5-7'); const start = Number(m[1]), end = Number(m[2] || m[1]); if (start < 1 || end < start || end - start > 23) throw new Error('页码范围无效，最多24页'); for (let p = start; p <= end; p++) out.push(p) } if (new Set(out).size !== out.length || out.length > 24) throw new Error('页码重复或超过24页'); return out }
function analyze() { void action(async () => { const startedRevision = revision; emit('invalidated'); draft.value = undefined; findingIndex.value = 0; const selections = rows.value.filter(r => r.selected).map(r => ({ attachmentId: r.attachmentId, purpose: r.purpose, view: r.view, organ: r.organ, pages: pages(r.pageText) })); const task = await api<ExamAiTask>('analysis', { selections, clinicalContext: context.value }); if (startedRevision !== revision) { await api('invalidate', {}); return } analysis.value = task; dirty.value = false; poll() }, 'ANALYSIS') }
function addFinding() { reviewChanged(); findings.value.push({ structure: '', status: 'NOT_EVALUABLE', description: '', measurement: '', origin: 'DOCTOR', sourceRefs: [], limitation: '' }); findingIndex.value = findings.value.length - 1 }
function removeFinding() { findings.value.splice(findingIndex.value, 1); reviewChanged() }
function toggleLesion3d(f: Finding) {
  if (f.lesion3d) {
    delete f.lesion3d
  } else {
    f.lesion3d = {
      lesionId: `L${findingIndex.value + 1}`,
      organ: 'LUNG',
      side: 'LEFT',
      positionLabel: '',
      coordinates: { x: 0, y: 0, z: 0 },
      measurementText: f.measurement || '',
      doctorNote: '',
      source: 'DOCTOR_CONFIRMED',
      status: 'CONFIRMED',
    }
  }
  reviewChanged()
}
function confirm() { void action(async () => { if (!analysis.value) return; analysis.value = await api<ExamAiTask>(`tasks/${analysis.value.id}/confirm`, { version: analysis.value.confirmedVersion, findings: findings.value }); dirty.value = false }) }
function generate() { void action(async () => { if (!confirmed.value || !analysis.value) return; emit('invalidated'); draft.value = undefined; draft.value = await api<ExamAiTask>(`tasks/${analysis.value.id}/report`, { version: analysis.value.confirmedVersion }); poll() }, 'REPORT') }
function adopt() { void action(async () => { if (!draft.value || !report.value) return; draft.value = await api<ExamAiTask>(`tasks/${draft.value.id}/adopt`, {}); emit('adopted', draft.value.id, draft.value.result as ReportData) }) }
function discard() { void action(async () => { emit('invalidated'); if (analysis.value) { analysis.value = await api<ExamAiTask>(`tasks/${analysis.value.id}/review-edit`, {}); dirty.value = true } draft.value = undefined }) }
function poll() { clearTimeout(timer); if (!alive || !active.value) return; timer = setTimeout(async () => { const task = active.value; const startedRevision = revision; if (!task) return; try { const latest = await api<ExamAiTask>(`tasks/${task.id}`); if (!alive || startedRevision !== revision) return; if (latest.kind === 'ANALYSIS') { analysis.value = latest; if (latest.status === 'SUCCEEDED') findings.value = clone((latest.result as AnalysisData).analysis.findings) } else draft.value = latest; if (latest.status === 'FAILED' || latest.status === 'STALE') error.value = latest.error || '资料或所见已变更，请重新识别'; poll() } catch (e) { error.value = (e as Error).message; if (analysis.value?.id === task.id) analysis.value = undefined; if (draft.value?.id === task.id) draft.value = undefined } }, 2000) }
async function preview(id: number, page: number) { try { pagePreview.value = await api<ExamPreview>(`attachments/${id}/preview?page=${page}`); previewId.value = id; previewOpen.value = true } catch (e) { error.value = (e as Error).message } }
function previewRef(ref: string) { const s = sources.value.find(s => s.ref === ref); if (s) void preview(s.attachmentId, s.page) }
onMounted(() => { void action(async () => { const tasks = await api<ExamAiTask[]>('tasks'); if (!alive) return; analysis.value = tasks.find(t => t.kind === 'ANALYSIS' && t.sourceType !== 'DICOM' && !['STALE', 'FAILED'].includes(t.status)); if (analysis.value) { const a = analysis.value; context.value = a.clinicalContext; rows.value = a.selections.map(s => ({ ...s, selected: true, pageText: s.pages?.join(',') || '' })); if (props.attachments.length) syncRows(); findings.value = clone(a.confirmedFindings.length ? a.confirmedFindings : (a.result as AnalysisData | null)?.analysis.findings || []); draft.value = tasks.find(t => t.parentId === a.id && !['STALE', 'FAILED'].includes(t.status)); poll() } }, '正在加载检查资料') })
onBeforeUnmount(() => { alive = false; clearTimeout(timer) })
</script>

<style scoped>
.exam-ai { border-bottom: 1px solid var(--border); padding-bottom: 18px; margin-bottom: 20px; }
h3 { font-size: 16px; margin: 16px 0 8px; } p, li, label, summary { font-size: 13px; line-height: 1.6; }
.muted { color: var(--muted); } .warning { color: var(--danger); white-space: pre-wrap; }
fieldset { border: 0; padding: 0; min-width: 0; margin: 0; } label { display: flex; flex-direction: column; gap: 4px; margin: 8px 0; }
input:not([type=checkbox]), textarea, select { min-width: 0; width: 100%; padding: 7px; border: 1px solid var(--border); border-radius: 6px; background: var(--surface); color: var(--fg); box-sizing: border-box; }
textarea { resize: vertical; } button { cursor: pointer; } button:disabled { cursor: not-allowed; opacity: .55; }
.source-row, .finding, .report { border: 1px solid var(--border); border-radius: 8px; padding: 10px; margin: 10px 0; }
.row-heading, .actions, .source-links { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; } .row-heading label { display: block; flex: 1; overflow-wrap: anywhere; }
.metadata { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
.lesion-toggle { display: flex; flex-direction: row; align-items: center; gap: 7px; padding: 8px; border: 1px solid var(--accent); border-radius: 6px; background: var(--accent-bg); }
.lesion-toggle input { width: auto; }
.lesion-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; padding: 10px; border: 1px solid #f1b0b0; border-radius: 8px; background: #fff8f8; }
.lesion-fields .field-hint { grid-column: 1 / -1; margin: 0; color: var(--muted); }
.coordinate-fields { display: grid; grid-column: 1 / -1; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; }
.pre, pre { white-space: pre-wrap; overflow-wrap: anywhere; } .quality { background: var(--warning-soft); padding: 10px; margin: 12px 0; border-radius: 8px; } .quality ul { padding-left: 20px; }
.rag-status { color: var(--accent); } details { margin: 12px 0; overflow-wrap: anywhere; } .page-image { overflow: auto; max-height: 70vh; } .page-image img { max-width: 100%; height: auto; display: block; margin: auto; }
.progress-button { display: inline-flex; align-items: center; gap: 8px; }
.loading-spinner { display: inline-block; width: 18px; height: 18px; flex: 0 0 18px; box-sizing: border-box; border: 2px solid currentColor; border-right-color: transparent; border-radius: 50%; animation: exam-spin .8s linear infinite; }
.processing-status { display: flex; align-items: center; gap: 12px; padding: 14px; margin: 12px 0; border: 1px solid var(--accent); border-radius: 8px; background: var(--accent-light, var(--bg)); color: var(--accent); }
.processing-status p { margin: 4px 0 0; color: var(--muted); }
.paged-panel { min-width: 0; border: 1px solid var(--border); border-radius: 8px; overflow: hidden; margin: 12px 0; }
/* 所见每页只显示一条，按内容自然撑高，由外层报告卡片统一滚动；嵌套固定高度会截断底部字段。 */
.finding-scroll { overflow-wrap: anywhere; box-sizing: border-box; }
.report-scroll { overflow-y: auto; overflow-wrap: anywhere; scrollbar-gutter: stable; box-sizing: border-box; }
.finding { border: 0; margin: 0; }
.report-scroll { height: 340px; padding: 14px; }
.page-controls { display: flex; align-items: center; justify-content: space-between; gap: 8px; padding: 10px; border-top: 1px solid var(--border); background: var(--bg); }
.page-controls span { font-size: 12px; text-align: center; color: var(--muted); }
.page-controls button { flex-shrink: 0; padding: 6px 8px; border: 1px solid var(--border); border-radius: 6px; background: var(--surface); color: var(--fg); }
.quality { max-height: 180px; overflow-y: auto; overflow-wrap: anywhere; }
@keyframes exam-spin { to { transform: rotate(360deg); } }
@media(prefers-reduced-motion: reduce) { .loading-spinner { animation: none; } }
@media(max-width: 640px) { .metadata { grid-template-columns: 1fr; } .lesion-fields { grid-template-columns: 1fr; } .coordinate-fields { grid-template-columns: 1fr; } .lesion-fields .field-hint { grid-column: auto; } }
</style>
