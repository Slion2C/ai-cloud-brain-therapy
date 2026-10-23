<template>
  <div class="player">
    <p v-if="!view.rangesVisible" class="small hint">参考范围暂不显示，{{ view.rangeMode === 'AFTER_MARK' ? '标完关键异常后显示' : '提交后显示' }}，请按自己掌握的范围判断。</p>
    <LabReport :blocks="view.labs" :priors="view.priors" :marking="marking" :marks="marks" :disabled="busy" caption-prefix="" @toggle="toggleMark" />

    <ol v-if="view.steps.length" class="history" aria-live="polite">
      <li v-for="(s, i) in view.steps" :key="s.prompt.id" class="step">
        <p v-if="s.prompt.intro" class="intro">{{ s.prompt.intro }}</p>
        <p class="q"><span class="no">第 {{ i + 1 }} 步</span>{{ s.prompt.prompt }}</p>
        <p class="mine">你的回答：{{ answerText(s) }}</p>
        <div v-for="r in s.revealed" :key="r.id" class="reveal" :class="{ supervisor: r.supervisor }">
          <p v-if="r.supervisor" class="tag">带教补开</p>
          <p v-if="r.reaction" class="reaction">{{ r.reaction }}</p>
          <LabReport v-if="r.lab" :blocks="[r.lab]" :priors="null" :marking="false" :marks="[]" :disabled="true"
            :caption-prefix="r.title ? `${r.title} · ` : ''" />
        </div>
        <div class="feedback">
          <p class="rate" :class="rateClass(s.rate)">{{ rateText(s.rate) }}</p>
          <p v-if="s.targets" class="small">关键异常：{{ s.targets.map(metricName).join('、') }}</p>
          <p v-if="s.expectedValue != null" class="small">参考答案：{{ s.expectedValue }}{{ s.prompt.unit ? ` ${s.prompt.unit}` : '' }}（允许误差 ±{{ s.tolerance }}）</p>
          <ul v-if="s.feedback.length" class="opts">
            <li v-for="o in s.feedback" :key="o.id" :class="{ picked: o.picked }">
              <span class="level">{{ levelText(o.level) }}</span>
              <span>{{ o.picked ? '你选了 · ' : '' }}{{ o.text }}</span>
              <span v-if="o.feedback" class="small">：{{ o.feedback }}</span>
            </li>
          </ul>
          <p v-if="s.explain" class="explain">{{ s.explain }}</p>
        </div>
      </li>
    </ol>

    <form v-if="view.current" class="current" @submit.prevent="confirm">
      <p class="small">第 {{ view.steps.length + 1 }} / {{ view.total }} 步 · 确认后不能修改</p>
      <p v-if="view.current.intro" class="intro">{{ view.current.intro }}</p>
      <fieldset :disabled="busy">
        <legend>{{ view.current.prompt }}</legend>
        <p v-if="marking" class="small">在上方报告的「标记」列勾选，已选 {{ marks.length }} 项。</p>
        <div v-else-if="view.current.type === 'NUMBER'" class="number">
          <label :for="`num-${view.current.id}`">你的答案</label>
          <input :id="`num-${view.current.id}`" v-model="value" type="text" inputmode="decimal" autocomplete="off" maxlength="20" />
          <span v-if="view.current.unit" class="unit">{{ view.current.unit }}</span>
        </div>
        <ul v-else class="cards">
          <li v-for="o in view.current.options ?? []" :key="o.id">
            <label class="card">
              <input :type="view.current.type === 'MULTI' ? 'checkbox' : 'radio'" :name="`step-${view.current.id}`" :value="o.id"
                :checked="picks.includes(o.id)" @change="toggle(o.id)" />
              <span class="box" :class="{ round: view.current.type !== 'MULTI' }" aria-hidden="true" />
              <span class="text">{{ o.text }}</span>
            </label>
          </li>
        </ul>
      </fieldset>
      <div class="actions">
        <span v-if="view.current.type === 'MULTI'" class="small">可多选</span>
        <button type="submit" class="primary" :disabled="busy || !ready">确认这一步</button>
      </div>
    </form>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import LabReport from './LabReport.vue'
import type { ReadingView, StepChoice, StepView } from '@/types/training'

const props = defineProps<{ view: ReadingView; busy?: boolean }>()
const emit = defineEmits<{ step: [choice: StepChoice]; dirty: [dirty: boolean] }>()

const picks = ref<string[]>([])
const marks = ref<number[]>([])
const value = ref('')
// a new step starts empty
watch(() => props.view.current?.id, () => { picks.value = []; marks.value = []; value.value = '' })
// A choice on the current step that was not sent yet; it is gone once the step is answered and the next one starts.
watch(() => !!props.view.current && (picks.value.length > 0 || marks.value.length > 0 || value.value.trim() !== ''), d => emit('dirty', d))

const marking = computed(() => props.view.current?.type === 'MARK')
const parsed = computed(() => {
  const v = value.value.trim().replace('，', '.')
  return v && Number.isFinite(Number(v)) ? Number(v) : null
})
const ready = computed(() => {
  const t = props.view.current?.type
  return t === 'MARK' ? marks.value.length > 0 : t === 'NUMBER' ? parsed.value != null : picks.value.length > 0
})

function toggle(id: string) {
  if (props.view.current?.type !== 'MULTI') { picks.value = [id]; return }
  picks.value = picks.value.includes(id) ? picks.value.filter(x => x !== id) : [...picks.value, id]
}
function toggleMark(i: number) {
  marks.value = marks.value.includes(i) ? marks.value.filter(x => x !== i) : [...marks.value, i].sort((a, b) => a - b)
}
function confirm() {
  const c = props.view.current
  if (!c || !ready.value) return
  emit('step', { node: c.id, picks: c.type === 'SINGLE' || c.type === 'MULTI' ? picks.value : null,
    marks: c.type === 'MARK' ? marks.value : null, value: c.type === 'NUMBER' ? parsed.value : null })
}

const metrics = computed(() => new Map(props.view.labs.flatMap(b => b.metrics.map(m => [m.index, m.name] as const))))
const metricName = (i: number) => metrics.value.get(i) ?? `第${i + 1}项`
function answerText(s: StepView) {
  const a = s.answer
  if (a.marks?.length) return a.marks.map(metricName).join('、')
  if (a.value != null) return `${a.value}${s.prompt.unit ? ` ${s.prompt.unit}` : ''}`
  return (a.picks ?? []).map(id => s.prompt.options?.find(o => o.id === id)?.text ?? id).join('、') || '—'
}
const rateText = (r: number) => r >= 1 ? '本步满分' : r <= 0 ? '本步不得分' : `本步得 ${Math.round(r * 100)}%`
const rateClass = (r: number) => r >= 1 ? 'ok' : r <= 0 ? 'bad' : 'part'
const LEVEL: Record<string, string> = { BEST: '最佳', PARTIAL: '部分对', WRONG: '不对', REQUIRED: '应做', OPTIONAL: '可做', UNNECESSARY: '不必要' }
const levelText = (l: string) => LEVEL[l] ?? l
</script>

<style scoped>
.player { display: flex; flex-direction: column; gap: 14px; min-width: 0; }
.small { margin: 0; font-size: 13px; color: var(--muted); }
.hint { padding: 6px 10px; border-radius: var(--radius-sm); background: var(--accent-light); }
p { margin: 0; }
.history { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 12px; }
.step { display: flex; flex-direction: column; gap: 6px; padding: 12px; border: 1px solid var(--border); border-radius: var(--radius-md); }
.intro { font-size: 14px; color: var(--muted); }
.q { font-weight: 600; font-size: 14px; }
.no { margin-right: 8px; color: var(--accent); }
.mine { font-size: 14px; overflow-wrap: anywhere; }
.reveal { display: flex; flex-direction: column; gap: 6px; padding: 8px 10px; border-left: 3px solid var(--accent); background: var(--accent-light); border-radius: var(--radius-sm); }
.reveal.supervisor { border-left-style: dashed; }
.tag { font-size: 12px; font-weight: 600; color: var(--accent); }
.reaction { font-size: 14px; }
.feedback { display: flex; flex-direction: column; gap: 4px; padding-top: 6px; border-top: 1px dashed var(--border); }
.rate { font-weight: 600; font-size: 14px; }
.rate.ok { color: var(--success); }
.rate.part { color: var(--warning, var(--accent)); }
.rate.bad { color: var(--danger); }
.opts { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 2px; font-size: 13px; }
.opts li { overflow-wrap: anywhere; }
.opts li.picked { font-weight: 600; }
.level { display: inline-block; min-width: 3.5em; margin-right: 6px; padding: 0 6px; border: 1px solid var(--border); border-radius: 999px; font-size: 12px; font-weight: 500; text-align: center; }
.explain { font-size: 14px; }
.current { display: flex; flex-direction: column; gap: 8px; padding: 12px; border: 1px solid var(--accent); border-radius: var(--radius-md); }
fieldset { border: 0; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 8px; min-width: 0; }
legend { padding: 0; margin-bottom: 8px; font-weight: 600; font-size: 15px; }
.cards { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 8px; }
.cards li { border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); transition: border-color 0.15s, background 0.15s; }
.cards li:hover:not(:has(input:disabled)) { border-color: var(--accent); }
.cards li:has(input:checked) { border-color: var(--accent); background: var(--accent-light); }
.cards li:has(input:focus-visible) { outline: 2px solid var(--accent); outline-offset: 1px; }
/* 原生 input 只做视觉隐藏，键盘和读屏照常可用 */
.card { position: relative; display: flex; align-items: center; gap: 8px; padding: 9px 12px; font-size: 14px; cursor: pointer; }
.card input { position: absolute; opacity: 0; width: 1px; height: 1px; margin: 0; }
.card:has(input:disabled) { cursor: not-allowed; opacity: 0.75; }
.box { flex-shrink: 0; display: grid; place-items: center; width: 16px; height: 16px; border: 1.5px solid var(--border); border-radius: 4px; background: var(--surface); color: #fff; font-size: 11px; line-height: 1; }
.box.round { border-radius: 50%; }
.card:has(input:checked) .box { border-color: var(--accent); background: var(--accent); }
.card:has(input:checked) .box::after { content: '✓'; }
.card:has(input:checked) .text { color: var(--accent); font-weight: 600; }
.text { min-width: 0; overflow-wrap: anywhere; }
.number { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; font-size: 14px; }
.number input { width: 140px; height: 32px; padding: 0 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); font: inherit; background: var(--surface); color: var(--fg); }
.number input:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.unit { color: var(--muted); }
.actions { display: flex; justify-content: flex-end; align-items: center; gap: 10px; }
button { height: 32px; padding: 0 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button.primary { background: var(--accent); border-color: var(--accent); color: #fff; font-weight: 600; }
button:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
</style>
