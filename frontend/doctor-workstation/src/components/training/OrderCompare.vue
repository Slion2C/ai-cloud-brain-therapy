<template>
  <div class="compare">
    <p v-if="score" class="score" role="status">
      必开项目命中 {{ score.requiredHit }} / {{ score.requiredTotal }}
      <template v-if="score.unnecessaryPicked.length"> · 多开不必要 {{ score.unnecessaryPicked.length }} 项</template>
      <template v-if="score.optionalPicked.length"> · 可选项目 {{ score.optionalPicked.length }} 项（不计分）</template>
    </p>
    <div class="scroll-x"><table>
      <thead><tr><th scope="col">项目</th><th scope="col">教师判断</th><th scope="col">你是否开立</th><th scope="col">说明</th></tr></thead>
      <tbody>
        <tr v-for="r in rows" :key="r.code" :class="verdict(r)">
          <td>{{ r.name }}</td>
          <td>{{ TRAINING_LEVEL_LABEL[r.level] }}</td>
          <td>{{ r.picked ? '已开' : '未开' }}<span v-if="verdict(r) === 'miss'" class="tag">漏开</span><span v-else-if="verdict(r) === 'extra'" class="tag">多开</span></td>
          <td class="small">
            <span v-if="r.reason">教师：{{ r.reason }}</span>
            <span v-if="r.myReason"><template v-if="r.reason">；</template>你：{{ r.myReason }}</span>
          </td>
        </tr>
      </tbody>
    </table></div>
  </div>
</template>

<script setup lang="ts">
import { TRAINING_LEVEL_LABEL } from '@/types/training'
import type { OrderScore, TrainingOrderLevel } from '@/types/training'

export interface OrderCompareRow { code: string; name: string; level: TrainingOrderLevel; reason: string | null; picked: boolean; myReason: string | null }

defineProps<{ rows: OrderCompareRow[]; score: OrderScore | null }>()

function verdict(r: OrderCompareRow) {
  if (r.level === 'REQUIRED') return r.picked ? 'hit' : 'miss'
  if (r.level === 'UNNECESSARY' && r.picked) return 'extra'
  return ''
}
</script>

<style scoped>
.compare { display: flex; flex-direction: column; gap: 8px; }
.score { margin: 0; padding: 8px 12px; border-radius: var(--radius-sm); background: var(--accent-soft); font-size: 14px; }
.scroll-x { overflow-x: auto; }
table { width: 100%; min-width: 480px; border-collapse: collapse; font-size: 13px; }
th, td { text-align: left; padding: 6px 8px; border-bottom: 1px solid var(--border); }
th { color: var(--muted); font-weight: 500; }
tr.hit td:first-child { color: var(--success); }
tr.miss, tr.extra { background: var(--danger-soft, #fff1f0); }
tr.miss td, tr.extra td { color: var(--danger, #b42318); }
tr.miss td:first-child, tr.extra td:first-child { font-weight: 600; }
.tag { margin-left: 6px; font-size: 12px; padding: 0 6px; border-radius: 999px; background: var(--danger-soft); color: var(--danger); }
.small { font-size: 12px; color: var(--muted); }
</style>
