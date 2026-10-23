<template>
  <section class="ai-explain" aria-labelledby="ai-explain-title">
    <h3 id="ai-explain-title">AI 讲解<span v-if="stageLabel" class="sub"> · {{ stageLabel }}</span></h3>
    <p class="notice">{{ TRAINING_AI_NOTICE }}</p>

    <p v-if="!submitted" class="small">提交后可以查看 AI 针对你答错或漏掉部分的讲解。</p>
    <p v-else-if="loading && !notes" class="small" role="status">正在读取讲解…</p>

    <template v-else-if="notes?.submitted">
      <div v-if="notes.allCorrect" class="ok">
        <p><strong>本部分与答案一致。</strong></p>
        <p v-if="notes.teacherNote" class="small">教师说明：{{ notes.teacherNote }}</p>
      </div>
      <div v-else-if="!notes.explain" class="empty">
        <p class="small">有 {{ notes.wrongCount }} 处与答案不一致<template v-if="notes.stageNo === 1">，另附初步判断的对照</template>。</p>
        <button type="button" class="primary" :disabled="busy" @click="explain">{{ busy ? '正在生成…' : '生成 AI 讲解' }}</button>
      </div>
      <template v-else>
        <p class="overview">{{ notes.explain.overview }}</p>
        <ol class="items">
          <li v-for="it in notes.explain.items" :key="it.ref"><strong>{{ it.label }}</strong><p>{{ it.text }}</p></li>
        </ol>
        <template v-if="notes.explain.takeaways.length">
          <h4>要点</h4>
          <ul class="takeaways"><li v-for="t in notes.explain.takeaways" :key="t">{{ t }}</li></ul>
        </template>
        <p v-if="notes.explain.references?.length" class="refs">讲解参考：<template v-for="(r, i) in notes.explain.references" :key="r.title">{{ i ? '；' : '' }}{{ r.title }}（{{ r.source || '来源未记录' }}{{ r.reviewStatus === 'REVIEWED' ? '' : '，未经审核' }}）</template></p>
        <p v-else class="refs">讲解依据：教师答案和说明（暂无教学资料可引用）。</p>
      </template>

      <template v-if="notes.allCorrect || notes.explain">
        <ul v-if="notes.followUps.length" class="follow-ups" aria-label="追问记录">
          <li v-for="(f, i) in notes.followUps" :key="i"><p class="q">问：{{ f.question }}</p><p class="a">{{ f.answer }}</p></li>
        </ul>
        <form v-if="notes.followUpsLeft > 0" class="ask" @submit.prevent="followUp">
          <label :for="inputId" class="small">追问（还可 {{ notes.followUpsLeft }} 次）</label>
          <div class="row">
            <input :id="inputId" v-model="question" type="text" maxlength="200" :disabled="busy" placeholder="例如：为什么这条所见不能采纳？" />
            <button type="submit" :disabled="busy || !question.trim()">追问</button>
          </div>
        </form>
        <p v-else class="small">本部分追问次数已用完。</p>
      </template>
    </template>

    <p v-if="error" class="error" role="alert">{{ error }}</p>
  </section>
</template>

<script setup lang="ts">
/** Post-submit tutor: explanation and follow-ups for one stage (stageNo null for single-stage cases). AI never changes the score. */
import { ref, watch } from 'vue'
import { askAiFollowUp, fetchAiNotes, requestAiExplain } from '@/composables/useTraining'
import { TRAINING_AI_NOTICE } from '@/types/training'
import type { TrainingAiNotes } from '@/types/training'

const props = defineProps<{ caseId: number; stageNo: number | null; submitted: boolean; stageLabel?: string }>()

const notes = ref<TrainingAiNotes | null>(null)
const loading = ref(false), busy = ref(false), error = ref(''), question = ref('')
const inputId = `ai-q-${Math.random().toString(36).slice(2, 8)}`

async function load() {
  notes.value = null; error.value = ''
  if (!props.submitted) return
  loading.value = true
  try { notes.value = (await fetchAiNotes(props.caseId, props.stageNo)) ?? null } catch (e) { error.value = (e as Error).message } finally { loading.value = false }
}

async function act(task: () => Promise<TrainingAiNotes>) {
  busy.value = true; error.value = ''
  try { notes.value = await task(); return true } catch (e) { error.value = (e as Error).message; return false } finally { busy.value = false }
}
function explain() { return act(() => requestAiExplain(props.caseId, props.stageNo)) }
async function followUp() {
  const q = question.value.trim()
  if (q && await act(() => askAiFollowUp(props.caseId, props.stageNo, q))) question.value = ''
}

watch(() => [props.caseId, props.stageNo, props.submitted], load, { immediate: true })
</script>

<style scoped>
.ai-explain { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px; display: flex; flex-direction: column; gap: 10px; }
h3 { margin: 0; font-size: 16px; }
h4 { margin: 0; font-size: 14px; }
.sub { font-weight: 400; font-size: 13px; color: var(--muted); }
p { margin: 0; }
.notice { font-size: 12px; color: var(--muted); padding: 6px 8px; border-radius: var(--radius-sm); background: var(--accent-soft); }
.small { font-size: 13px; color: var(--muted); }
.ok { padding: 10px 12px; border-radius: var(--radius-sm); background: var(--success-soft); display: flex; flex-direction: column; gap: 4px; }
.empty { display: flex; flex-direction: column; gap: 8px; align-items: flex-start; }
.overview { font-size: 14px; line-height: 1.7; }
.items, .takeaways, .follow-ups { margin: 0; padding-left: 18px; font-size: 14px; line-height: 1.7; display: flex; flex-direction: column; gap: 6px; }
.refs { margin: 8px 0 0; font-size: 12px; color: var(--muted); line-height: 1.6; }
.follow-ups { list-style: none; padding: 0; border-top: 1px solid var(--border); padding-top: 8px; }
.follow-ups .q { font-weight: 600; }
.follow-ups .a { white-space: pre-wrap; }
.ask { display: flex; flex-direction: column; gap: 4px; }
.row { display: flex; gap: 8px; }
input { flex: 1; min-width: 0; height: 32px; padding: 0 8px; font: inherit; font-size: 14px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); }
button { height: 32px; padding: 0 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; white-space: nowrap; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button.primary { background: var(--accent); border-color: var(--accent); color: #fff; font-weight: 600; }
button:focus-visible, input:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.error { color: var(--danger); font-size: 13px; }
</style>
