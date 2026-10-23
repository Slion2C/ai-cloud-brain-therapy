<template>
  <section class="free-consult" aria-label="模拟问诊对话">
    <template v-if="!submitted">
      <div class="opening" aria-label="患者开场陈述">
        <span class="avatar" aria-hidden="true">患</span>
        <div><span class="speaker">患者</span><p>{{ opening || '患者已就诊，请开始问诊。' }}</p></div>
      </div>
      <p class="small">模拟对话模式：用自己的话向患者提问，也可以说「听诊肺部」做查体。每轮回答都会出现在对话记录中，关键问题漏问会在提交后指出。</p>
      <ol v-if="log.length" class="log" aria-label="问诊记录" aria-live="polite">
        <li v-for="(m, i) in log" :key="i" :class="{ miss: !m.matched }">
          <p class="me">你：{{ m.q }}</p>
          <p class="reply"><span v-if="m.matched && m.category === '查体'" class="tag">查体</span>{{ m.a }}<span v-if="m.repeat" class="small">（已问过）</span></p>
        </li>
      </ol>
      <form class="ask-row" @submit.prevent="send">
        <label :for="inputId" class="sr-only">向患者提问</label>
        <input :id="inputId" v-model="text" type="text" maxlength="200" :disabled="busy || asking"
          placeholder="例如：发烧几天了？最高多少度？" />
        <button type="submit" class="send" :disabled="busy || asking || !text.trim()">{{ asking ? '…' : '提问' }}</button>
      </form>
      <p v-if="freeLeft != null && freeLeft <= 10" class="small">还可自由提问 {{ freeLeft }} 次。</p>
      <p v-if="error" class="error" role="alert">{{ error }}</p>
    </template>

    <details ref="listEl" class="list" :open="listOpen || submitted" @toggle="onToggle">
      <summary>{{ submitted ? '问诊与查体对照' : '需要提示时查看问诊方向' }}</summary>
      <ConsultQuestionPanel :questions="questions" :asked="asked" :key-questions="keyQuestions" :submitted="submitted" :busy="busy || asking"
        @ask="id => emit('ask', id)" />
    </details>
  </section>
</template>

<script setup lang="ts">
/**
 * Stage 1 free-text consult. The server maps the text onto one preset question and answers with the teacher's text,
 * so the score is the same as clicking that question; unmatched text gets a fixed "not recorded" reply.
 * The preset list stays available as a hint; opening it is recorded but costs nothing.
 */
import { ref, watch } from 'vue'
import ConsultQuestionPanel from './ConsultQuestionPanel.vue'
import { askFreeQuestion, reportTrainingEvent } from '@/composables/useTraining'
import type { ConsultQuestion, ConsultQuestionCategory, StagedDetail } from '@/types/training'

const props = defineProps<{ caseId: number; questions: ConsultQuestion[]; asked: string[]; opening?: string | null; keyQuestions?: string[] | null; submitted: boolean; busy: boolean }>()
const emit = defineEmits<{ ask: [id: string]; detail: [detail: StagedDetail] }>()

interface Line { q: string; a: string; matched: boolean; category: ConsultQuestionCategory; repeat: boolean }
const inputId = `free-q-${Math.random().toString(36).slice(2, 8)}`
const text = ref(''), asking = ref(false), error = ref(''), freeLeft = ref<number | null>(null)
const listOpen = ref(false), listReported = ref(false)
const listEl = ref<HTMLDetailsElement>()
const byFree = new Set<string>()
const line = (q: ConsultQuestion): Line => ({ q: q.prompt, a: q.answer ?? '', matched: true, category: q.category, repeat: false })
// Rebuild the record from what was already asked, e.g. after a reload.
const log = ref<Line[]>(props.asked.map(id => props.questions.find(q => q.id === id)).filter((q): q is ConsultQuestion => !!q).map(line))

// Questions asked from the list show up in the record too.
watch(() => props.asked, (now, before) => {
  for (const id of now) {
    if (before?.includes(id) || byFree.has(id)) continue
    const q = props.questions.find(x => x.id === id)
    if (q) log.value.push(line(q))
  }
})

function onToggle() {
  listOpen.value = !!listEl.value?.open
  if (listOpen.value && !listReported.value && !props.submitted) {
    listReported.value = true
    void reportTrainingEvent(props.caseId, 'CONSULT_LIST_OPENED')
  }
}

async function send() {
  const q = text.value.trim()
  if (!q) return
  asking.value = true; error.value = ''
  try {
    const res = await askFreeQuestion(props.caseId, q)
    if (res.reply.matchedId) byFree.add(res.reply.matchedId)
    log.value.push({ q, a: res.reply.text, matched: !!res.reply.matchedId, category: res.reply.category, repeat: !!res.reply.matchedId && !res.reply.firstTime })
    freeLeft.value = res.freeLeft
    text.value = ''
    emit('detail', res.detail)
  } catch (e) {
    error.value = (e as Error).message
    // When the AI is down or the quota is used up, the list is the way to keep going.
    if (error.value.includes('问题清单')) listOpen.value = true
  } finally { asking.value = false }
}
</script>

<style scoped>
.free-consult { display: flex; flex-direction: column; gap: 10px; }
p { margin: 0; }
.small { font-size: 13px; color: var(--muted); }
.opening { display: flex; align-items: flex-start; gap: 9px; padding: 10px 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--bg, var(--surface)); }
.opening > div { min-width: 0; }
.avatar { display: grid; place-items: center; width: 28px; height: 28px; flex: 0 0 28px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); font-size: 12px; font-weight: 700; }
.speaker { display: block; margin-bottom: 3px; color: var(--muted); font-size: 11px; }
.opening p { font-size: 14px; line-height: 1.7; white-space: pre-wrap; }
.log { list-style: none; margin: 0; padding: 10px; display: flex; flex-direction: column; gap: 10px; max-height: 360px; overflow-y: auto;
  border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--bg, var(--surface)); }
.log li { display: flex; flex-direction: column; gap: 4px; font-size: 14px; line-height: 1.7; }
.me { align-self: flex-end; max-width: 85%; padding: 4px 10px; border-radius: var(--radius-sm); background: var(--accent-soft); }
.reply { align-self: flex-start; max-width: 85%; padding: 4px 10px; border-radius: var(--radius-sm); border: 1px solid var(--border); background: var(--surface); white-space: pre-wrap; }
.miss .reply { color: var(--muted); }
.tag { margin-right: 6px; font-size: 12px; padding: 0 6px; border-radius: 8px; background: var(--info-soft); color: var(--info); }
.ask-row { display: flex; gap: 8px; }
input { flex: 1; min-width: 0; height: 34px; padding: 0 10px; font: inherit; font-size: 14px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); }
.send { height: 34px; padding: 0 14px; border: 1px solid var(--accent); border-radius: var(--radius-sm); background: var(--accent); color: #fff; font-weight: 600; cursor: pointer; }
.send:disabled { opacity: 0.55; cursor: not-allowed; }
input:focus-visible, .send:focus-visible, summary:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.list { border: 1px solid var(--border); border-radius: var(--radius-sm); padding: 6px 10px; }
.list[open] { padding-bottom: 10px; }
summary { cursor: pointer; font-size: 14px; font-weight: 600; padding: 2px 0; }
.list[open] summary { margin-bottom: 8px; }
.error { color: var(--danger); font-size: 13px; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
</style>
