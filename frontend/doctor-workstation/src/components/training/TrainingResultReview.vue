<template>
  <section class="result-review" aria-label="结果解读与判断路径对照">
    <header class="review-header">
      <div><span class="eyebrow">诊断依据可视化</span><h3>结果解读 · 判断路径对照</h3></div>
      <span class="review-label">AI 教学复盘 · 待教师确认</span>
    </header>
    <p class="hint">图中只整理双方在原文明确写出的步骤；箭头必须有可核对的关系原句。它不还原隐藏思维链，也不计入成绩。</p>
    <p v-if="loading" class="loading" role="status">正在读取原答案并分析你的结果解读…</p>
    <div v-if="error" class="review-error" role="alert"><p>{{ error }}</p><button type="button" :disabled="loading" @click="load">重新生成复盘</button></div>
    <template v-if="data">
      <p v-if="!hasTeacherResult" class="reference-note">教师尚未填写完整的结果解读原答案。目前依据已发布的初步判断、说明及指标答案对照；缺少依据的部分标为“证据不足”。</p>
      <template v-if="data.review">
        <p class="overview">{{ data.review.overview }}</p>
        <div class="review-stats" aria-label="复盘状态统计">
          <span v-for="status in STATUSES" :key="status" :class="['status-count', status.toLowerCase()]">{{ STATUS_LABEL[status] }} <strong>{{ axes.filter(a => a.status === status).length }}</strong></span>
        </div>
        <div class="axis-tabs" aria-label="选择复盘维度"><button v-for="axis in axes" :key="axis.code" type="button" :class="axis.status.toLowerCase()" :aria-pressed="active === axis.code" @click="active = axis.code">{{ AXIS_LABEL[axis.code] }} · {{ STATUS_LABEL[axis.status] }}</button></div>
        <div class="path-head"><strong>学生原文中的步骤</strong><span>AI 提取 · 待教师核验</span><strong>教师原文中的步骤</strong></div>
        <div class="path-map" role="group" aria-label="学生和教师原文明示步骤的双列流程图">
          <section v-for="side in SIDES" :key="side" class="flow-lane" :aria-label="side === 'STUDENT' ? '学生原文步骤' : '教师原文步骤'">
            <template v-for="(node, i) in flowNodes(side)" :key="node.id">
              <button type="button" :class="['path-node', nodeTone(node), { selected: active === node.axis }]"
                :aria-label="`${AXIS_LABEL[node.axis]}，${STATUS_LABEL[statusFor(node.axis)]}，查看复盘依据`"
                :aria-pressed="active === node.axis" @click="active = node.axis">
                <span class="node-step">{{ AXIS_LABEL[node.axis] }} · {{ sourceOf(node.sourceId)?.label || node.sourceId }}</span>
                <span>{{ node.quote }}</span>
              </button>
              <div v-if="edgeAfter(side, i)" class="flow-link">
                <span class="relation-label">{{ RELATION_LABEL[edgeAfter(side, i)!.relation] }}</span>
                <span class="flow-arrow" aria-hidden="true">↓</span>
                <small>关系依据：{{ edgeAfter(side, i)!.quote }}</small>
              </div>
            </template>
            <p v-if="!flowNodes(side).length" class="flow-empty">{{ side === 'STUDENT' ? '没有从学生原文中识别到可核验的判断步骤。' : '教师原文中没有可核验的判断步骤。' }}</p>
          </section>
        </div>
        <article v-if="selected" :class="['axis-detail', selected.status.toLowerCase()]" aria-live="polite">
          <h4>{{ AXIS_LABEL[selected.code] }} <span class="badge">{{ STATUS_LABEL[selected.status] }}</span></h4>
          <p>{{ selected.feedback }}</p>
          <div class="summary-grid"><p><strong>学生已写内容</strong>{{ selected.studentSummary }}</p><p><strong>教师已写内容</strong>{{ selected.teacherSummary }}</p></div>
          <div class="quote-grid">
            <figure v-for="(quote, i) in selected.quotes" :key="i">
              <figcaption>{{ sourceOf(quote.sourceId)?.label || quote.sourceId }}</figcaption>
              <blockquote><template v-for="(part, j) in quoteHighlights(quote.text, flaggedQuotes(quote.sourceId))" :key="j"><mark v-if="part.different" class="flagged">{{ part.text }}</mark><template v-else>{{ part.text }}</template></template></blockquote>
            </figure>
          </div>
        </article>
      </template>
      <details class="originals" open>
        <summary>查看学生原文与教师原答案</summary>
        <p class="hint">红色仅定位 AI 提出的学生解读偏差，待教师核验；青色为教师参考依据。关键遗漏用标签提示，不把教师答案标成错误。文字不同本身不标红。</p>
        <div class="original-grid">
          <section v-for="kind in ['STUDENT', 'TEACHER']" :key="kind" :aria-label="kind === 'STUDENT' ? '学生原文' : '教师原答案'">
            <h4>{{ kind === 'STUDENT' ? '学生原文' : '教师原答案' }}</h4>
            <article v-for="source in data.sources.filter(s => s.kind === kind)" :key="source.id" class="original-source">
              <h5>{{ source.label }}</h5>
              <p><template v-for="(part, i) in highlighted(source)" :key="i"><mark v-if="part.different" :class="quoteTone(source)">{{ part.text }}</mark><template v-else>{{ part.text }}</template></template></p>
            </article>
          </section>
        </div>
      </details>
      <p class="hint">AI 复盘不计入自动成绩；“证据不足”保留未能判断的部分，具体评价由教师确认。</p>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { fetchResultReview, generateResultReview } from '@/composables/useTraining'
import type { ResultReview, ReviewAxisCode, ReviewFlowNode, ReviewSource, ReviewStatus } from '@/types/training'
import { quoteHighlights } from '@/utils/trainingTextDiff'

const props = defineProps<{ caseId: number; snapshot?: ResultReview }>()
const data = ref<ResultReview | null>(null), loading = ref(false), error = ref('')
const active = ref<ReviewAxisCode>('EVIDENCE')
const CODES: ReviewAxisCode[] = ['EVIDENCE', 'INTERPRETATION', 'DIFFERENTIAL', 'PLAN']
const SIDES = ['STUDENT', 'TEACHER'] as const
const STATUSES: ReviewStatus[] = ['MATCH', 'DIFFERENCE', 'MISSING', 'UNSCORABLE']
const AXIS_LABEL: Record<ReviewAxisCode, string> = { EVIDENCE: '关键证据', INTERPRETATION: '结果解读', DIFFERENTIAL: '诊断与鉴别', PLAN: '下一步评估' }
const STATUS_LABEL: Record<ReviewStatus, string> = { MATCH: '要点一致', DIFFERENCE: '解读偏差', MISSING: '关键遗漏', UNSCORABLE: '证据不足' }
const RELATION_LABEL = { BASED_ON: '依据', INTERPRETS: '解读', CONSIDERS: '考虑 / 鉴别', NEXT_STEP: '下一步', QUALIFIES: '结论限制', CONTRADICTS: '明确矛盾' } as const
const axes = computed(() => CODES.flatMap(code => data.value?.review?.axes.filter(a => a.code === code) || []))
const selected = computed(() => axes.value.find(a => a.code === active.value))
const hasTeacherResult = computed(() => data.value?.sources.some(s => s.id === 'T3'))
const sourceOf = (id: string) => data.value?.sources.find(s => s.id === id)
function statusFor(code: ReviewAxisCode): ReviewStatus { return axes.value.find(a => a.code === code)?.status || 'UNSCORABLE' }
function flowNodes(side: 'STUDENT' | 'TEACHER') { return data.value?.review?.flow?.nodes.filter(node => node.side === side) || [] }
function nodeTone(node: ReviewFlowNode) {
  if (node.side === 'TEACHER') return 'reference'
  const axis = axes.value.find(a => a.code === node.axis)
  const cited = axis?.quotes.some(q => q.sourceId === node.sourceId && (q.text.includes(node.quote) || node.quote.includes(q.text)))
  return axis?.status === 'DIFFERENCE' && cited ? 'difference' : 'neutral'
}
function quoteTone(source?: ReviewSource) {
  if (!selected.value || !['DIFFERENCE', 'MISSING'].includes(selected.value.status)) return ''
  return source?.kind === 'TEACHER' ? 'reference' : selected.value.status === 'DIFFERENCE' && source?.kind === 'STUDENT' ? 'flagged' : ''
}
function edgeAfter(side: 'STUDENT' | 'TEACHER', index: number) {
  const nodes = flowNodes(side), from = nodes[index], to = nodes[index + 1]
  return from && to ? data.value?.review?.flow?.edges.find(edge => edge.from === from.id && edge.to === to.id) : undefined
}
function flaggedQuotes(sourceId: string) {
  const axis = selected.value
  if (axis?.status !== 'DIFFERENCE') return []
  return flowNodes('STUDENT').filter(node => node.sourceId === sourceId && node.axis === axis.code && axis.quotes.some(q => q.sourceId === sourceId && (q.text.includes(node.quote) || node.quote.includes(q.text)))).map(node => node.quote)
}
function highlighted(source: ReviewSource) {
  const quotes = source.kind === 'STUDENT' ? flaggedQuotes(source.id)
    : selected.value && ['DIFFERENCE', 'MISSING'].includes(selected.value.status)
      ? selected.value.quotes.filter(q => q.sourceId === source.id).map(q => q.text) : []
  return quoteHighlights(source.text, quotes)
}
let sequence = 0
async function load() {
  const request = ++sequence
  loading.value = true; error.value = ''
  try {
    const existing = await fetchResultReview(props.caseId)
    if (request !== sequence) return
    data.value = existing
    if (!existing.review) {
      const generated = await generateResultReview(props.caseId)
      if (request !== sequence) return
      data.value = generated
    }
    active.value = axes.value.find(a => ['DIFFERENCE', 'MISSING'].includes(a.status))?.code || 'EVIDENCE'
  } catch (e) { if (request === sequence) error.value = (e as Error).message }
  finally { if (request === sequence) loading.value = false }
}
watch(() => [props.caseId, props.snapshot], () => {
  sequence++
  if (props.snapshot) { data.value = props.snapshot; loading.value = false; error.value = ''; active.value = 'EVIDENCE' }
  else { data.value = null; void load() }
}, { immediate: true })
</script>

<style scoped>
.result-review { display: flex; flex-direction: column; gap: 14px; margin-top: 10px; border-top: 1px solid var(--border); padding-top: 22px; }
.review-header { display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; }
.review-header h3 { margin: 4px 0 0; font-size: 18px; }
.eyebrow { font-size: 11px; letter-spacing: .12em; color: var(--accent); }
.review-label { padding: 5px 9px; background: var(--accent-soft); color: var(--accent); border-radius: 6px; font-size: 12px; }
.hint { margin: 0; color: var(--muted); font-size: 12px; line-height: 1.8; }
.loading, .overview { margin: 0; padding: 14px; background: var(--accent-soft); border-radius: 8px; font-size: 14px; line-height: 1.8; }
.review-error { border: 1px solid #f4c4bd; padding: 12px; border-radius: 8px; color: var(--danger, #b42318); }
.reference-note { border-left: 3px solid #c88c2d; margin: 0; padding: 10px 12px; background: #fff8e9; color: #785718; font-size: 12px; line-height: 1.8; }
.review-stats { display: flex; flex-wrap: wrap; gap: 8px; }
.axis-tabs { display: flex; flex-wrap: wrap; gap: 6px; }
.axis-tabs button { height: auto; padding: 7px 10px; border: 1px solid var(--node-border); background: var(--node-bg); color: var(--node-color); font-size: 11px; }
.axis-tabs button[aria-pressed=true] { box-shadow: 0 0 0 1px var(--node-color); }
.status-count { padding: 5px 10px; font-size: 12px; border-radius: 20px; background: var(--surface-alt, #f3f6f5); }
.status-count strong { margin-left: 5px; }
.difference, .missing { --node-color: #b42318; --node-bg: #fff4f2; --node-border: #f1b7ae; }
.match { --node-color: #147349; --node-bg: #f0f9f3; --node-border: #b3dac2; }
.unscorable { --node-color: #86601e; --node-bg: #fffaed; --node-border: #e4cf9e; }
.neutral { --node-color: #52675d; --node-bg: #f7f9f8; --node-border: #d8e1dc; }
.reference { --node-color: #247478; --node-bg: #f0f8f8; --node-border: #b4d8d7; }
.status-count { color: var(--node-color); background: var(--node-bg); }
.path-head, .path-map { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 14px; }
.path-head { font-size: 13px; text-align: center; color: var(--muted); }
.path-head strong:first-child { grid-column: 1; grid-row: 1; }
.path-head strong:last-child { grid-column: 2; grid-row: 1; }
.path-head strong { color: var(--fg); }
.path-head > span { grid-column: 1 / -1; grid-row: 2; font-size: 11px; }
.path-map { align-items: start; }
.flow-lane { min-width: 0; display: flex; flex-direction: column; align-items: stretch; gap: 8px; max-height: 600px; overflow-y: auto; padding: 3px; scrollbar-width: thin; }
button { font: inherit; cursor: pointer; border-radius: 8px; }
.path-node { text-align: left; border: 1px solid var(--node-border); background: var(--node-bg); color: var(--fg); padding: 12px; display: flex; flex-direction: column; gap: 8px; font-size: 13px; line-height: 1.8; overflow-wrap: anywhere; }
.path-node { width: 100%; height: auto; min-height: 70px; }
.node-step { font-size: 11px; font-weight: 700; color: var(--node-color); }
.path-node.selected { box-shadow: 0 0 0 2px var(--node-border); }
.flow-link { display: flex; flex-direction: column; align-items: center; gap: 3px; color: var(--muted); text-align: center; }
.relation-label { font-size: 11px; color: var(--accent); }
.flow-arrow { font-size: 20px; line-height: 1; color: var(--accent); }
.flow-link small { font-size: 11px; line-height: 1.6; overflow-wrap: anywhere; }
.flow-empty { margin: 0; padding: 12px; border-left: 3px solid #d3b269; background: #fffaed; color: #785718; font-size: 12px; line-height: 1.8; }
.axis-detail { padding: 15px; border: 1px solid var(--node-border); border-left: 4px solid var(--node-color); border-radius: 8px; background: var(--node-bg); }
h4 { margin: 0 0 8px; font-size: 14px; }h5 { margin: 0 0 6px; font-size: 12px; color: var(--muted); }
.badge { margin-left: 7px; color: var(--node-color); font-size: 11px; font-weight: 500; }
.axis-detail > p { font-size: 13px; line-height: 1.9; margin: 8px 0 12px; }
.quote-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
.summary-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; margin-bottom: 10px; font-size: 12px; line-height: 1.8; }
.summary-grid p { margin: 0; }.summary-grid strong { display: block; margin-bottom: 3px; }
figure { margin: 0; padding: 10px; border-radius: 6px; background: var(--surface); }figcaption { font-size: 11px; color: var(--muted); }
blockquote { margin: 7px 0 0; white-space: pre-wrap; overflow-wrap: anywhere; font-size: 12px; line-height: 1.8; }
.originals { border: 1px solid var(--border); border-radius: 8px; padding: 12px; }.originals summary { font-size: 13px; font-weight: 600; cursor: pointer; margin-bottom: 10px; }
.original-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 18px; margin-top: 14px; }
.original-grid > section { min-width: 0; }.original-source { padding: 10px 0; border-top: 1px solid var(--border); }
.original-source p { margin: 0; white-space: pre-wrap; overflow-wrap: anywhere; font-size: 12px; line-height: 1.9; }
mark { background: #ffe4df; color: #b42318; border-radius: 2px; }
mark.reference { color: #247478; background: #dff1f0; }
button:focus-visible, summary:focus-visible { outline: 2px solid var(--accent); outline-offset: 3px; }
@media(max-width: 640px) { .path-head { font-size: 12px; gap: 6px; }.path-head > span { text-align: center; }.path-map { gap: 8px; }.path-node { min-height: 84px; padding: 9px; font-size: 12px; }.flow-link small { font-size: 10px; }.quote-grid, .original-grid, .summary-grid { grid-template-columns: 1fr; } }
</style>
