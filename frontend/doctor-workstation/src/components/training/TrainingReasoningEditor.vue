<template>
  <section class="reasoning-editor" aria-label="诊断依据与判断变化">
    <header>
      <div><h4>诊断与证据</h4><span class="state" role="status">{{ stateLabel }}</span></div>
      <button v-if="editable" type="button" :disabled="working || disabled" @click="generate"><MagicStick aria-hidden="true" />整理我的依据</button>
    </header>
    <p v-if="error" class="error" role="alert">{{ error }} <button type="button" :disabled="working" @click="load">重新读取</button></p>
    <p v-if="working" class="state" role="status">{{ activity }}</p>
    <template v-if="data">
      <p v-if="outdated || data.stale" class="notice">正文或资料已更新，原整理需要重新核对。</p>
      <p v-if="!document.links.length" class="empty">待补充：尚未记录诊断与病例证据的明确关联。</p>
      <article v-for="(link, index) in document.links" :key="index" class="evidence-item">
        <div class="item-head">
          <label>诊断原文<input v-model="link.diagnosis" maxlength="100" :disabled="!editable || working || disabled" /></label>
          <label>证据关系<select v-model="link.relation" :disabled="!editable || working || disabled"><option value="SUPPORTS">支持</option><option value="AGAINST">反对</option><option value="UNCERTAIN">尚不确定</option></select></label>
          <button v-if="editable" type="button" class="icon" title="删除这条关联" aria-label="删除这条关联" :disabled="working || disabled" @click="document.links.splice(index, 1)"><Delete /></button>
        </div>
        <div class="quotes">
          <LearningQuoteInput v-model="link.statement" :sources="data.sources" kind="STUDENT" label="我的判断原句" :disabled="!editable || working || disabled" />
          <LearningQuoteInput v-model="link.evidence" :sources="data.sources" kind="CASE" label="病例证据原句" :disabled="!editable || working || disabled" />
        </div>
      </article>
      <button v-if="editable && document.links.length < 24" type="button" :disabled="working || disabled" @click="addLink"><Plus aria-hidden="true" />补充关联</button>

      <template v-if="stageNo === 3">
        <h4>判断变化记录</h4>
        <p class="state">检查后判断 · 已可回顾教师初步答案</p>
        <p v-if="!document.changes.length" class="empty">尚未记录明确的判断变化及原因。</p>
        <article v-for="(change, index) in document.changes" :key="index" class="change-item">
          <div class="change-map" aria-label="初步判断、新增证据与当前判断">
            <button type="button" class="change-node" @click="locate(change.initial)"><small>初步判断</small>{{ change.initial.text || '待补充' }}</button>
            <ArrowRight v-if="hasConnection(change)" class="arrow" aria-label="明确关联" />
            <span v-else class="disconnected">未连接</span>
            <button type="button" class="change-node evidence" @click="change.evidence[0] && locate(change.evidence[0])"><small>新增检查证据</small>{{ change.evidence.map(q => q.text).join('；') || '待补充' }}</button>
            <ArrowRight v-if="hasConnection(change)" class="arrow" aria-label="明确关联" />
            <span v-else class="disconnected">未连接</span>
            <button type="button" class="change-node" @click="locate(change.current)"><small>当前判断 · {{ DECISION[change.decision] }}</small>{{ change.current.text || '待补充' }}</button>
          </div>
          <details :open="editable">
            <summary>变化原因与原文</summary>
            <div class="item-head">
              <label>判断变化<select v-model="change.decision" :disabled="!editable || working || disabled"><option value="KEEP">保留</option><option value="ADJUST">调整</option><option value="UNCERTAIN">暂不能确定</option></select></label>
              <button v-if="editable" type="button" class="icon" title="删除这条变化" aria-label="删除这条变化" :disabled="working || disabled" @click="document.changes.splice(index, 1)"><Delete /></button>
            </div>
            <div class="quotes">
              <LearningQuoteInput v-model="change.initial" :sources="data.sources" source-id="S1" label="初步判断原句" :disabled="!editable || working || disabled" />
              <LearningQuoteInput v-model="change.current" :sources="data.sources" source-id="S3" label="当前判断原句" :disabled="!editable || working || disabled" />
            </div>
            <LearningQuoteInput v-for="(_, qi) in change.evidence" :key="qi" v-model="change.evidence[qi]!" :sources="data.sources" kind="CASE" label="变化所依据的检查原句" :disabled="!editable || working || disabled" />
            <div v-if="editable" class="actions">
              <button type="button" :disabled="working || disabled || change.evidence.length >= 8" @click="change.evidence.push(blankQuote())"><Plus aria-hidden="true" />增加证据</button>
              <button v-if="change.evidence.length" type="button" :disabled="working || disabled" @click="change.evidence.pop()">移除末条证据</button>
            </div>
            <label>变化原因<textarea v-model="change.reason" maxlength="400" rows="2" :disabled="!editable || working || disabled" /></label>
          </details>
        </article>
        <button v-if="editable && document.changes.length < 12" type="button" :disabled="working || disabled" @click="addChange"><Plus aria-hidden="true" />记录判断变化</button>
      </template>
      <details v-if="located" ref="quotePanel" open class="located">
        <summary>{{ data.sources.find(s => s.id === located?.sourceId)?.label }} · 定位原文</summary>
        <p><template v-for="(part, i) in quoteHighlights(data.sources.find(s => s.id === located?.sourceId)?.text || '', [located.text])" :key="i"><mark v-if="part.different">{{ part.text }}</mark><template v-else>{{ part.text }}</template></template></p>
      </details>
      <div v-if="editable" class="actions">
        <button type="button" :disabled="working || disabled" @click="save(false)">保存整理草稿</button>
        <button type="button" class="primary" :disabled="working || disabled" @click="save(true)"><Check aria-hidden="true" />确认符合我的表达</button>
      </div>
    </template>
  </section>
</template>
<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { ArrowRight, Check, Delete, MagicStick, Plus } from '@element-plus/icons-vue'
import LearningQuoteInput from './LearningQuoteInput.vue'
import { fetchReasoning, generateReasoning, saveReasoning } from '@/composables/useTraining'
import { quoteHighlights } from '@/utils/trainingTextDiff'
import type { JudgmentChange, ReasoningDocument, ReasoningView, ReviewQuote } from '@/types/training'

const props = defineProps<{ caseId: number; stageNo: number; sourceText: string; submitted?: boolean; draftToken?: string; disabled?: boolean; prepare?: () => Promise<void> }>()
const emit = defineEmits<{ dirty: [value: boolean] }>()
const data = ref<ReasoningView>(), document = ref<ReasoningDocument>({ links: [], changes: [] })
const error = ref(''), working = ref(false), activity = ref(''), outdated = ref(false), baseline = ref('')
const located = ref<ReviewQuote>(), quotePanel = ref<HTMLElement>()
const DECISION = { KEEP: '保留', ADJUST: '调整', UNCERTAIN: '暂不能确定' }
const editable = computed(() => !props.submitted && data.value?.writable !== false)
const stateLabel = computed(() => !data.value ? '正在读取' : data.value.frozen ? '已随本次作答保存' : !data.value.writable ? '本次未确认 · 可在修订中补充' : data.value.confirmed && !outdated.value ? '已确认表达 · 医学判断待核验' : '待核对 · 不计分')
const dirty = computed(() => editable.value && JSON.stringify(document.value) !== baseline.value)
watch(dirty, value => emit('dirty', value))
watch(() => props.sourceText, () => { if (data.value) outdated.value = true })
function apply(value: ReasoningView) {
  data.value = value; document.value = structuredClone(value.document); baseline.value = JSON.stringify(document.value); outdated.value = false
}
async function run(label: string, task: () => Promise<void>) {
  working.value = true; activity.value = label; error.value = ''
  try { await task() } catch (e) { error.value = e instanceof Error ? e.message : '学习记录暂不可用' } finally { working.value = false }
}
let sequence = 0
async function load() {
  const current = ++sequence
  await run('正在读取学习记录…', async () => {
    const value = await fetchReasoning(props.caseId, props.stageNo, props.draftToken)
    if (current === sequence) apply(value)
  })
}
async function generate() {
  await run('正在整理原文中的依据…', async () => {
    await props.prepare?.()
    const text = props.sourceText
    apply(await generateReasoning(props.caseId, props.stageNo, props.draftToken))
    if (props.sourceText !== text) outdated.value = true
  })
}
async function save(confirmed: boolean) {
  await run('正在保存学习记录…', async () => {
    await props.prepare?.()
    const fresh = await fetchReasoning(props.caseId, props.stageNo, props.draftToken)
    if (data.value?.sourceHash !== fresh.sourceHash) {
      data.value = fresh; outdated.value = true
      throw new Error('正文已更新，请核对现有引文后再次保存或确认。')
    }
    apply(await saveReasoning(props.caseId, props.stageNo, { sourceHash: fresh.sourceHash, document: document.value, confirmed }, props.draftToken))
  })
}
const blankQuote = (sourceId = ''): ReviewQuote => ({ sourceId, text: '' })
function addLink() { document.value.links.push({ diagnosis: '', statement: blankQuote(props.stageNo === 1 ? 'S1' : 'S3'), evidence: blankQuote(), relation: 'UNCERTAIN' }) }
function addChange() { document.value.changes.push({ initial: blankQuote('S1'), current: blankQuote('S3'), evidence: [], decision: 'UNCERTAIN', reason: '' }) }
function hasConnection(change: JudgmentChange) { return !!change.initial.text && !!change.current.text && !!change.reason.trim() && change.evidence.some(q => !!q.text) }
async function locate(quote: ReviewQuote) { located.value = quote; await nextTick(); quotePanel.value?.scrollIntoView?.({ block: 'nearest', behavior: 'smooth' }) }
watch(() => [props.caseId, props.stageNo, props.submitted, props.draftToken], () => { void load() }, { immediate: true })
onBeforeUnmount(() => { sequence++; emit('dirty', false) })
</script>
<style scoped>
.reasoning-editor { border-top: 1px solid var(--border); padding-top: 18px; display: flex; flex-direction: column; gap: 14px; min-width: 0; }
header, .item-head, .actions { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; }
h4 { font-size: 15px; margin: 0 0 4px; }
.state, .empty { font-size: 12px; color: var(--muted); margin: 0; }
.error { color: var(--danger); font-size: 13px; }
.notice { border-left: 3px solid #af8725; padding: 8px 10px; background: #fff9e8; color: #76591d; font-size: 13px; }
.evidence-item, .change-item { border: 1px solid var(--border); border-radius: 6px; padding: 12px; display: flex; flex-direction: column; gap: 12px; min-width: 0; }
label { display: flex; flex-direction: column; gap: 5px; font-size: 12px; min-width: 0; flex: 1; }
input, textarea, select { width: 100%; min-width: 0; box-sizing: border-box; font: inherit; color: var(--fg); background: var(--surface); border: 1px solid var(--border); border-radius: 4px; padding: 7px; }
.quotes { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
button { display: inline-flex; align-items: center; justify-content: center; gap: 6px; font: inherit; font-size: 12px; cursor: pointer; border: 1px solid var(--border); border-radius: 4px; padding: 7px 10px; background: var(--surface); color: var(--fg); max-width: 100%; }
button:disabled { opacity: .55; cursor: default; }
button svg { width: 15px; height: 15px; flex-shrink: 0; }
.icon { width: 32px; height: 32px; padding: 7px; flex-shrink: 0; }
.primary { background: var(--accent); color: white; }
.change-map { display: grid; grid-template-columns: minmax(0, 1fr) 24px minmax(0, 1fr) 24px minmax(0, 1fr); gap: 7px; align-items: center; }
.change-node { text-align: left; display: flex; flex-direction: column; align-items: stretch; min-height: 100px; overflow-wrap: anywhere; line-height: 1.7; }
.change-node small { color: var(--muted); font-size: 11px; }
.change-node.evidence { background: #f0f8f6; border-color: #b7d7ce; }
.arrow { width: 20px; color: #487d71; }
.disconnected { font-size: 10px; color: var(--muted); writing-mode: vertical-rl; justify-self: center; }
details { min-width: 0; }
summary { cursor: pointer; font-size: 12px; margin-bottom: 10px; }
.change-item details > * + * { margin-top: 10px; }
.located p { white-space: pre-wrap; overflow-wrap: anywhere; max-height: 260px; overflow-y: auto; font-size: 13px; line-height: 1.8; }
mark { background: #d9eee8; color: inherit; }
@media (max-width: 640px) {
  .quotes { grid-template-columns: minmax(0, 1fr); }
  .change-map { grid-template-columns: minmax(0, 1fr); }
  .arrow { justify-self: center; transform: rotate(90deg); }
  .disconnected { writing-mode: horizontal-tb; }
  .change-node { min-height: 70px; }
}
</style>
