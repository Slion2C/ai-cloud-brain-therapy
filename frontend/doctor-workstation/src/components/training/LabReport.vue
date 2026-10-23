<template>
  <div class="labs">
    <table v-for="b in blocks" :key="b.itemName">
      <caption>{{ captionPrefix }}{{ b.itemName }}</caption>
      <thead>
        <tr>
          <th v-if="marking" scope="col">标记</th>
          <th scope="col">指标</th><th scope="col">结果</th>
          <th v-for="p in priors ?? []" :key="p.label" scope="col">{{ p.label }}</th>
          <th scope="col">单位</th><th scope="col">参考范围</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="m in b.metrics" :key="m.index" :class="{ marked: marking && marks.includes(m.index) }">
          <td v-if="marking" class="mark">
            <input :id="`mark-${m.index}`" type="checkbox" :checked="marks.includes(m.index)" :disabled="disabled" @change="emit('toggle', m.index)" />
            <label :for="`mark-${m.index}`" class="sr-only">标记 {{ m.name }}</label>
          </td>
          <td class="name">{{ m.name }}</td>
          <td class="num" data-label="结果">{{ m.value }}</td>
          <td v-for="p in priors ?? []" :key="p.label" class="prior" :data-label="p.label">{{ priorOf(p, b.itemName, m.name) ?? '—' }}</td>
          <td data-label="单位">{{ m.unit || '—' }}</td>
          <td data-label="参考范围">{{ m.reference ?? '暂不显示' }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script setup lang="ts">
import type { LabBlock, PriorLab } from '@/types/training'

// Read-only report for the scripted reading; earlier results are matched to the current row by item and metric name.
defineProps<{ blocks: LabBlock[]; priors: PriorLab[] | null; marking: boolean; marks: number[]; disabled?: boolean; captionPrefix?: string }>()
const emit = defineEmits<{ toggle: [index: number] }>()

function priorOf(p: PriorLab, item: string, name: string) {
  const blocks = p.labs.filter(x => x.itemName === item)
  const m = (blocks.length ? blocks : p.labs).flatMap(x => x.metrics).find(x => x.name === name)
  return m ? `${m.value}` : null
}
</script>

<style scoped>
.labs { display: flex; flex-direction: column; gap: 14px; min-width: 0; }
table { width: 100%; border-collapse: collapse; font-size: 13px; }
caption { text-align: left; font-weight: 600; font-size: 14px; padding: 4px 0 8px; }
th, td { text-align: left; padding: 8px 10px; border-bottom: 1px solid var(--border); vertical-align: middle; background: none; }
th { color: var(--muted); font-weight: 500; font-size: 12px; background: var(--accent-light); }
.num { font-weight: 600; font-variant-numeric: tabular-nums; }
.prior { color: var(--muted); font-variant-numeric: tabular-nums; }
.mark { width: 44px; }
.mark input { width: 18px; height: 18px; accent-color: var(--accent); cursor: pointer; }
.mark input:disabled { cursor: not-allowed; }
.mark input:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
tr.marked { background: var(--accent-light); }
tr.marked .name { color: var(--accent); font-weight: 600; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }

/* 窄屏：每个指标一张卡片 */
@media (max-width: 640px) {
  table, tbody, tr, td { display: block; }
  thead { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
  caption { display: block; }
  tr { position: relative; border: 1px solid var(--border); border-radius: var(--radius-md); padding: 10px 12px; margin-bottom: 10px; }
  td { border: 0; padding: 2px 0; }
  td.name { font-weight: 600; font-size: 14px; padding-bottom: 4px; }
  td.mark { position: absolute; top: 8px; right: 10px; width: auto; }
  td.mark input { width: 22px; height: 22px; }
  td[data-label] { display: flex; justify-content: space-between; gap: 12px; }
  td[data-label]::before { content: attr(data-label); color: var(--muted); flex-shrink: 0; }
}
</style>
