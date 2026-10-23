<template>
  <div class="labs">
    <table v-for="b in blocks" :key="b.itemName">
      <caption>{{ b.itemName }}</caption>
      <thead>
        <tr><th scope="col">指标</th><th scope="col">结果</th><th scope="col">单位</th><th scope="col">参考范围</th><th v-if="!readingOnly" scope="col">你的判断</th><th v-if="keys && !readingOnly" scope="col">答案</th></tr>
      </thead>
      <tbody>
        <tr v-for="m in b.metrics" :key="m.index" :class="rowClass(m.index)">
          <td class="name">{{ m.name }}</td>
          <td class="num" data-label="结果">{{ m.value }}</td>
          <td data-label="单位">{{ m.unit || '—' }}</td>
          <td data-label="参考范围">{{ m.reference || '—' }}</td>
          <td v-if="!readingOnly" class="judge">
            <fieldset :disabled="disabled">
              <legend class="sr-only">{{ m.name }} 的判断</legend>
              <label v-for="(label, flag) in TRAINING_LAB_FLAG_LABEL" :key="flag">
                <input type="radio" :name="`lab-${m.index}`" :value="flag" :checked="flagOf(m.index) === flag" @change="judge(m.index, flag)" /> {{ label }}
              </label>
            </fieldset>
          </td>
          <td v-if="keys && !readingOnly" class="answer" data-label="答案">
            {{ keyOf(m.index) ? TRAINING_LAB_FLAG_LABEL[keyOf(m.index)!.expected] : '—' }}
            <span v-if="keyOf(m.index)?.note" class="small">（{{ keyOf(m.index)!.note }}）</span>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script setup lang="ts">
import { TRAINING_LAB_FLAG_LABEL } from '@/types/training'
import type { LabBlock, LabJudge, LabKey, TrainingLabFlag } from '@/types/training'

const props = defineProps<{ blocks: LabBlock[]; modelValue: LabJudge[]; keys?: LabKey[] | null; disabled?: boolean; readingOnly?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [labs: LabJudge[]] }>()

function flagOf(i: number) { return props.modelValue.find(j => j.index === i)?.flag }
function keyOf(i: number) { return props.keys?.find(k => k.index === i) }
function judge(index: number, flag: TrainingLabFlag) {
  emit('update:modelValue', [...props.modelValue.filter(j => j.index !== index), { index, flag }].sort((a, b) => a.index - b.index))
}
function rowClass(i: number) {
  const k = props.readingOnly ? undefined : keyOf(i)
  if (!k) return ''
  return flagOf(i) === k.expected ? 'match' : 'mismatch'
}
</script>

<style scoped>
.labs { display: flex; flex-direction: column; gap: 14px; min-width: 0; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
caption { text-align: left; font-weight: 600; font-size: 14px; padding: 4px 0 8px; }
th, td { text-align: left; padding: 8px 10px; border-bottom: 1px solid var(--border); vertical-align: middle; background: none; }
th { color: var(--muted); font-weight: 500; font-size: 12px; background: var(--accent-light); }
.num { font-weight: 600; font-variant-numeric: tabular-nums; }
fieldset { border: 0; padding: 0; margin: 0; display: flex; flex-wrap: nowrap; gap: 6px; }
/* 判断选项做成分段按钮，radio 仍在，键盘和读屏行为不变 */
fieldset label { position: relative; display: inline-flex; align-items: center; height: 28px; padding: 0 10px; border: 1px solid var(--border);
  border-radius: 999px; cursor: pointer; white-space: nowrap; transition: border-color 0.15s, background 0.15s, color 0.15s; }
fieldset label input { position: absolute; opacity: 0; width: 1px; height: 1px; }
fieldset label:has(input:checked) { border-color: var(--accent); background: var(--accent-soft); color: var(--accent); font-weight: 600; }
fieldset label:has(input:focus-visible) { outline: 2px solid var(--accent); outline-offset: 1px; }
fieldset:disabled label { cursor: not-allowed; opacity: 0.75; }
tr.match td.answer { color: var(--success); }
tr.mismatch td.answer { color: var(--danger); }
tr.match { background: color-mix(in oklch, var(--success) 5%, transparent); }
tr.mismatch { background: color-mix(in oklch, var(--danger) 5%, transparent); }
.small { font-size: 12px; color: var(--muted); }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }

/* 窄屏：每个指标一张卡片，判断按钮放在下面，不再横向滚动 */
@media (max-width: 640px) {
  table, tbody, tr, td { display: block; }
  thead { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
  caption { display: block; }
  tr { border: 1px solid var(--border); border-radius: var(--radius-md); padding: 10px 12px; margin-bottom: 10px; }
  td { border: 0; padding: 2px 0; }
  td.name { font-weight: 600; font-size: 14px; padding-bottom: 4px; }
  td[data-label] { display: flex; justify-content: space-between; gap: 12px; }
  td[data-label]::before { content: attr(data-label); color: var(--muted); flex-shrink: 0; }
  td.judge { padding-top: 8px; }
  td.answer { display: block; padding-top: 6px; margin-top: 6px; border-top: 1px dashed var(--border); }
  td.answer::before { content: '答案：'; }
  fieldset label { flex: 1; justify-content: center; height: 34px; }
}
</style>
