<template>
  <section class="learning-revisions" aria-label="学习修订记录">
    <header><h3>学习修订</h3><span class="learning-label">不计分</span></header>
    <p v-if="error" class="error" role="alert">{{ error }} <button type="button" :disabled="busy" @click="load">重新读取</button></p>
    <p v-if="busy" role="status">{{ activity }}</p>
    <template v-if="data">
      <nav class="version-nav" aria-label="选择作答版本">
        <button type="button" :aria-pressed="selected === 'original'" @click="select('original')">首次提交</button>
        <button v-for="revision in submitted" :key="revision.id" type="button" :aria-pressed="selected === revision.draftToken" @click="select(revision.draftToken)">修订 {{ revision.version }}</button>
        <button v-if="draft" type="button" :aria-pressed="selected === 'draft'" @click="select('draft')">修订草稿</button>
      </nav>
      <template v-if="selected === 'original'">
        <p class="original-text">{{ data.originalSummary || '首次提交未包含综合总结。' }}</p>
        <button type="button" :disabled="busy" @click="begin(data.originalSummary)"><EditPen aria-hidden="true" />{{ draft ? '继续修订草稿' : '从首次答案开始修订' }}</button>
      </template>
      <template v-else-if="selected === 'draft'">
        <label>修订后的结果总结<textarea v-model="summary" rows="10" maxlength="3000" :disabled="busy" /></label>
        <span class="muted">{{ summary.trim().length }} / 3000 字</span>
        <label>修改原因<textarea v-model="reason" rows="3" maxlength="1000" :disabled="busy" /></label>
        <div class="actions">
          <button type="button" :disabled="busy" @click="saveDraft">保存修订草稿</button>
          <button type="button" class="primary" :disabled="busy || summary.trim().length < 20 || !reason.trim()" @click="submit"><Check aria-hidden="true" />提交学习修订</button>
        </div>
        <TrainingReasoningEditor v-if="draft" :key="draft.draftToken" :case-id="caseId" :stage-no="3" :draft-token="draft.draftToken" :source-text="summary" :disabled="busy" :prepare="persistDraft" @dirty="reasoningDirty = $event" />
      </template>
      <template v-else-if="current">
        <p class="muted">修订 {{ current.version }} · {{ formatTime(current.submittedAt) }}</p>
        <p class="change-reason"><strong>修改原因：</strong>{{ current.changeReason }}</p>
        <div class="version-diff" aria-label="首次与修订文字对照">
          <section><h4>首次提交</h4><p><template v-for="(part, i) in textDifference(data.originalSummary, current.summary)" :key="i"><mark v-if="part.different" class="removed">{{ part.text }}</mark><template v-else>{{ part.text }}</template></template></p></section>
          <section><h4>修订 {{ current.version }}</h4><p><template v-for="(part, i) in textDifference(current.summary, data.originalSummary)" :key="i"><mark v-if="part.different" class="added">{{ part.text }}</mark><template v-else>{{ part.text }}</template></template></p></section>
        </div>
        <TrainingReasoningEditor :key="current.draftToken" :case-id="caseId" :stage-no="3" :draft-token="current.draftToken" :source-text="current.summary" submitted />
        <div class="actions">
          <button type="button" :disabled="busy" @click="begin(current!.summary)"><EditPen aria-hidden="true" />{{ draft ? '继续修订草稿' : '继续修订此版本' }}</button>
          <button type="button" :disabled="busy" @click="review"><Refresh aria-hidden="true" />{{ current.review ? '读取复评' : '生成修订复评' }}</button>
        </div>
        <template v-if="current.review">
          <div class="review-axis-table">
            <table aria-label="首次与修订四维反馈"><thead><tr><th>维度</th><th>首次提交</th><th>本次修订</th></tr></thead><tbody>
              <tr v-for="axis in current.review.original.review?.axes || []" :key="axis.code"><th>{{ AXES[axis.code] }}</th><td>{{ STATUSES[axis.status] }}</td><td>{{ STATUSES[current.review.revised.review?.axes.find(a => a.code === axis.code)?.status || 'UNSCORABLE'] }}</td></tr>
            </tbody></table>
          </div>
          <div class="version-nav" aria-label="复评内容切换"><button type="button" :aria-pressed="reviewSide === 'revised'" @click="reviewSide = 'revised'">修订反馈</button><button type="button" :aria-pressed="reviewSide === 'original'" @click="reviewSide = 'original'">首次反馈</button></div>
          <TrainingResultReview :case-id="caseId" :snapshot="current.review[reviewSide]" />
        </template>
      </template>
    </template>
  </section>
</template>
<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { Check, EditPen, Refresh } from '@element-plus/icons-vue'
import { ElMessageBox } from 'element-plus'
import TrainingReasoningEditor from './TrainingReasoningEditor.vue'
import TrainingResultReview from './TrainingResultReview.vue'
import { fetchLearningRevisions, reviewLearningRevision, saveLearningRevision, submitLearningRevision } from '@/composables/useTraining'
import { textDifference } from '@/utils/trainingTextDiff'
import type { LearningRevision, LearningRevisionList, ReviewAxisCode, ReviewStatus } from '@/types/training'

const props = defineProps<{ caseId: number }>()
const emit = defineEmits<{ dirty: [value: boolean] }>()
const data = ref<LearningRevisionList>(), selected = ref('original'), summary = ref(''), reason = ref(''), token = ref('')
const error = ref(''), busy = ref(false), activity = ref(''), baseline = ref(''), reasoningDirty = ref(false)
const reviewSide = ref<'original' | 'revised'>('revised')
const AXES: Record<ReviewAxisCode, string> = { EVIDENCE: '关键证据', INTERPRETATION: '结果解读', DIFFERENTIAL: '诊断与鉴别', PLAN: '下一步评估' }
const STATUSES: Record<ReviewStatus, string> = { MATCH: '要点一致', DIFFERENCE: '待核验偏差', MISSING: '关键遗漏', UNSCORABLE: '证据不足' }
const submitted = computed(() => data.value?.revisions.filter(r => r.submittedAt) || [])
const draft = computed(() => data.value?.revisions.find(r => !r.submittedAt))
const current = computed(() => submitted.value.find(r => r.draftToken === selected.value))
const inputKey = () => JSON.stringify([summary.value, reason.value])
const dirty = computed(() => selected.value === 'draft' && (inputKey() !== baseline.value || reasoningDirty.value))
watch(dirty, value => emit('dirty', value))
function update(row: LearningRevision) {
  if (!data.value) return
  data.value.revisions = [...data.value.revisions.filter(r => r.draftToken !== row.draftToken), row]
}
async function run(label: string, task: () => Promise<void>) {
  busy.value = true; activity.value = label; error.value = ''
  try { await task() } catch (e) { error.value = e instanceof Error ? e.message : '学习修订暂不可用' } finally { busy.value = false }
}
async function load() {
  await run('正在读取修订记录…', async () => {
    data.value = await fetchLearningRevisions(props.caseId)
    if (draft.value && selected.value === 'draft') restoreDraft()
  })
}
function restoreDraft() {
  if (!draft.value) return
  token.value = draft.value.draftToken; summary.value = draft.value.summary; reason.value = draft.value.changeReason; baseline.value = inputKey()
}
async function select(value: string) {
  if (dirty.value && value !== 'draft') {
    try { await ElMessageBox.confirm('修订草稿有未保存的内容，确定切换吗？', '切换版本', { confirmButtonText: '切换', cancelButtonText: '继续编辑' }) } catch { return }
  }
  selected.value = value; if (value === 'draft') restoreDraft()
}
async function persistDraft() {
  const row = await saveLearningRevision(props.caseId, { draftToken: token.value, summary: summary.value, changeReason: reason.value })
  update(row); baseline.value = inputKey()
}
async function begin(text: string) {
  if (draft.value) { await select('draft'); return }
  token.value = crypto.randomUUID(); summary.value = text; reason.value = ''
  await run('正在建立修订草稿…', async () => { await persistDraft(); selected.value = 'draft' })
}
async function saveDraft() { await run('正在保存修订草稿…', persistDraft) }
async function submit() {
  if (reasoningDirty.value) { error.value = '请先保存或确认修改过的依据整理。'; return }
  try { await ElMessageBox.confirm('提交后保留为独立学习版本，不计入原成绩。', '提交学习修订', { confirmButtonText: '提交修订', cancelButtonText: '继续编辑' }) } catch { return }
  await run('正在提交学习修订…', async () => {
    const row = await submitLearningRevision(props.caseId, { draftToken: token.value, summary: summary.value, changeReason: reason.value })
    update(row); baseline.value = inputKey(); selected.value = row.draftToken
  })
}
async function review() {
  if (!current.value) return
  await run('正在按同一教师资料复评首次答案与修订答案…', async () => { update(await reviewLearningRevision(props.caseId, current.value!.id)); reviewSide.value = 'revised' })
}
const formatTime = (value: string | null) => value ? new Date(value).toLocaleString('zh-CN') : ''
watch(() => props.caseId, () => { selected.value = 'original'; void load() }, { immediate: true })
onBeforeUnmount(() => emit('dirty', false))
</script>
<style scoped>
.learning-revisions { margin-top: 22px; padding-top: 20px; border-top: 1px solid var(--border); display: flex; flex-direction: column; gap: 14px; min-width: 0; }
header, .actions, .version-nav { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
header { justify-content: space-between; }
h3 { margin: 0; font-size: 17px; } h4 { margin: 0 0 8px; font-size: 13px; }
.learning-label { color: #366d60; font-size: 12px; }
button { display: inline-flex; align-items: center; justify-content: center; gap: 6px; font: inherit; font-size: 13px; padding: 8px 11px; border: 1px solid var(--border); border-radius: 4px; background: var(--surface); color: var(--fg); cursor: pointer; max-width: 100%; }
button svg { width: 15px; height: 15px; flex-shrink: 0; }
button:disabled { opacity: .55; cursor: default; }
.version-nav button[aria-pressed=true] { border-color: var(--accent); color: var(--accent); background: var(--accent-soft); }
.primary { color: white; background: var(--accent); }
label { display: flex; flex-direction: column; gap: 7px; font-size: 13px; }
textarea { width: 100%; box-sizing: border-box; resize: vertical; min-width: 0; border: 1px solid var(--border); border-radius: 4px; padding: 10px; background: var(--surface); color: var(--fg); font: inherit; line-height: 1.8; }
.muted { font-size: 12px; color: var(--muted); margin: 0; }
.error { font-size: 13px; color: var(--danger); }
.original-text, .change-reason, .version-diff p { white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.8; font-size: 13px; margin: 0; }
.version-diff { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); gap: 16px; }
.version-diff section { min-width: 0; }
mark { color: inherit; border-radius: 2px; }
.added { background: #def1e8; }
.removed { background: #e9edf1; }
.review-axis-table { overflow-x: auto; }
table { width: 100%; border-collapse: collapse; font-size: 12px; }
th, td { text-align: left; padding: 9px 7px; border-bottom: 1px solid var(--border); }
@media (max-width: 640px) { .version-diff { grid-template-columns: minmax(0,1fr); } }
</style>
