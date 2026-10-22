<template>
  <div class="challenge" role="group" :aria-label="`${c.caseCode} 挑战设置`">
    <label>专题
      <select v-model="draft.topic" :disabled="busy || !editable">
        <option value="" disabled>请选择</option>
        <option v-for="t in TRAINING_TOPICS" :key="t" :value="t">{{ TRAINING_TOPIC_LABEL[t] }}</option>
      </select>
    </label>
    <label>难度星级
      <select v-model.number="draft.difficulty" :disabled="busy || locked || !editable" :title="locked ? '已有学生提交，星级已锁定' : undefined">
        <option :value="0" disabled>请选择</option>
        <option v-for="n in 5" :key="n" :value="n">{{ n }} 星（满分 {{ n * POINTS_PER_STAR }}）</option>
      </select>
    </label>
    <label>分组（{{ TRAINING_TRACK_LABEL[c.track] }}）
      <select v-model="draft.group" :disabled="busy || !editable">
        <option value="">未选择</option>
        <option v-for="[code, label] in TRAINING_GROUPS[c.track]" :key="code" :value="code">{{ label }}</option>
      </select>
    </label>
    <label>题目来源
      <select v-model="draft.origin" :disabled="busy || !editable">
        <option v-for="(label, o) in TRAINING_ORIGIN_LABEL" :key="o" :value="o" :disabled="c.capturedVisit && o !== 'TEACHER'">{{ label }}</option>
      </select>
    </label>
    <label class="note">难度说明（选填）<input v-model="draft.note" maxlength="500" :disabled="busy || !editable" placeholder="如 关键线索需主动问出" /></label>
    <button v-if="editable" type="button" :disabled="busy || !dirty" @click="save">{{ busy ? '正在保存…' : '保存挑战设置' }}</button>
    <span v-if="editable" class="small">专题、星级和分组修改后自动保存</span>
    <span v-else class="small">已发布，挑战设置已锁定</span>
    <button v-if="editable" type="button" :disabled="busy || locked" @click="rateByAi">AI 评估</button>

    <p class="small wide">专题只在教师端和导出中使用，学生提交后才能看到；学生按专栏和分组找题。</p>
    <p v-if="locked" class="small wide">已有 {{ c.submittedCount }} 人提交，星级已锁定（积分按提交时的星级计算）。专题和说明仍可修改。</p>
    <div v-if="c.difficultyAi" class="ai wide" role="status">
      <p><strong>AI 评估：</strong><DifficultyStars :value="c.difficultyAi" />
        <span class="small">（{{ fmt(c.difficultyAiAt) }}，已填入专题、分组、星级和难度说明）</span>
        <button v-if="!locked && draft.difficulty !== c.difficultyAi" type="button" class="link" :disabled="busy" @click="adopt">采用星级</button>
      </p>
      <ul v-if="c.difficultyAiReasons.length"><li v-for="(r, i) in c.difficultyAiReasons" :key="i">{{ r }}</li></ul>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, watch } from 'vue'
import DifficultyStars from './DifficultyStars.vue'
import { aiRateDifficulty, updateTeacherCase } from '@/composables/useTraining'
import { POINTS_PER_STAR, TRAINING_GROUPS, TRAINING_ORIGIN_LABEL, TRAINING_TOPICS, TRAINING_TOPIC_LABEL, TRAINING_TRACK_LABEL } from '@/types/training'
import type { TrainingOrigin, TrainingTeacherCase, TrainingTopic, TrainingUpdateCase } from '@/types/training'

const props = defineProps<{ c: TrainingTeacherCase; busy: boolean; run: (task: () => Promise<void>) => Promise<void> }>()
const emit = defineEmits<{ saved: [c: TrainingTeacherCase] }>()

const draft = reactive({ topic: '' as TrainingTopic | '', difficulty: 0, note: '', group: '', origin: 'TEACHER' as TrainingOrigin })
const storageKey = `training-challenge:${props.c.id}`
function savedDraft() {
  return { topic: props.c.topic ?? '', difficulty: props.c.difficulty ?? 0, note: props.c.difficultyNote ?? '',
    group: props.c.group ?? '', origin: props.c.origin ?? 'TEACHER' }
}
function readStored() {
  try {
    const raw = sessionStorage.getItem(storageKey)
    return raw ? JSON.parse(raw) as typeof draft : null
  } catch { return null }
}
function applySaved() { Object.assign(draft, savedDraft()) }
const stored = readStored()
if (stored) {
  if (props.c.capturedVisit) stored.origin = props.c.origin ?? 'TEACHER'
  Object.assign(draft, stored)
} else applySaved()

const locked = computed(() => props.c.submittedCount > 0)
const editable = computed(() => !props.c.status || props.c.status === 'DRAFT')
const dirty = computed(() => draft.topic !== (props.c.topic ?? '') || draft.difficulty !== (props.c.difficulty ?? 0)
  || draft.note.trim() !== (props.c.difficultyNote ?? '') || draft.group !== (props.c.group ?? '') || draft.origin !== (props.c.origin ?? 'TEACHER'))

watch(() => [props.c.topic, props.c.difficulty, props.c.difficultyNote, props.c.group, props.c.origin], () => {
  sessionStorage.removeItem(storageKey)
  applySaved()
})
watch(draft, () => {
  if (!dirty.value) sessionStorage.removeItem(storageKey)
  else sessionStorage.setItem(storageKey, JSON.stringify({ ...draft }))
}, { deep: true })

/** Only changed fields, so an unchanged star count is never re-sent to a locked case. */
function payload(): TrainingUpdateCase {
  const body: TrainingUpdateCase = {}
  if (draft.topic && draft.topic !== props.c.topic) body.topic = draft.topic
  if (draft.difficulty && draft.difficulty !== props.c.difficulty) body.difficulty = draft.difficulty
  if (draft.note.trim() !== (props.c.difficultyNote ?? '')) body.difficultyNote = draft.note.trim()
  if (draft.group !== (props.c.group ?? '')) {
    const allowed = new Set((TRAINING_GROUPS[props.c.track] || []).map(([code]) => code))
    if (!draft.group || allowed.has(draft.group)) body.group = draft.group
  }
  if (!props.c.capturedVisit && draft.origin !== (props.c.origin ?? 'TEACHER')) body.origin = draft.origin
  return body
}

function fmt(v: string | null) { return v ? v.replace('T', ' ').slice(0, 16) : '' }
function save() {
  const body = payload()
  if (!Object.keys(body).length) return
  return props.run(async () => {
    try {
      emit('saved', await updateTeacherCase(props.c.id, body))
    } catch (e) {
      applySaved()
      sessionStorage.removeItem(storageKey)
      throw e
    }
  })
}
let autosaveReady = false
let autosaveTimer: ReturnType<typeof setTimeout> | undefined
onMounted(() => { autosaveReady = true })
watch(draft, () => {
  if (!autosaveReady || !editable.value || locked.value || !dirty.value || props.busy) return
  clearTimeout(autosaveTimer)
  autosaveTimer = setTimeout(() => { if (dirty.value && !props.busy) save() }, 400)
}, { deep: true })
function rateByAi() { return props.run(async () => { emit('saved', await aiRateDifficulty(props.c.id)) }) }
function adopt() { if (props.c.difficultyAi) draft.difficulty = props.c.difficultyAi }
</script>

<style scoped>
.challenge { display: flex; flex-wrap: wrap; gap: 10px; align-items: flex-end; margin: 8px 0; padding: 10px 12px; border-radius: var(--radius-sm); background: var(--bg-soft, var(--info-soft)); }
label { display: flex; flex-direction: column; gap: 4px; font-size: 13px; color: var(--muted); }
.note { flex: 1 1 220px; }
select, input { height: 34px; padding: 0 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); font: inherit; font-size: 14px; background: var(--surface); color: var(--fg); }
button { box-sizing: border-box; height: auto; min-height: 34px; max-width: 100%; padding: 6px 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; line-height: 1.35; white-space: normal; text-align: center; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button:focus-visible, select:focus-visible, input:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
button.link { height: auto; padding: 0 4px; border: 0; background: none; color: var(--accent); text-decoration: underline; }
.wide { flex-basis: 100%; margin: 0; }
.ai p { margin: 0; display: flex; flex-wrap: wrap; align-items: baseline; gap: 6px; font-size: 13px; }
.small { font-size: 12px; color: var(--muted); }
.ai ul { margin: 4px 0 0; padding-left: 18px; font-size: 13px; color: var(--muted); }
.small { font-size: 12px; color: var(--muted); }
</style>
