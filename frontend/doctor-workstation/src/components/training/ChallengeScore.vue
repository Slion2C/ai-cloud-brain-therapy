<template>
  <p v-if="scoreRate != null" class="challenge-score" role="status">
    本题得分率 <strong>{{ Math.round(scoreRate * 100) }}%</strong><template v-if="points != null && difficulty">，获得 <strong>{{ points }}</strong> 分（满分 {{ difficulty * POINTS_PER_STAR }}）</template><template v-else>，本题尚未定级，不计入积分</template>
    <router-link :to="{ path: '/training', query: { tab: 'board' } }">查看挑战榜</router-link>
  </p>
</template>

<script setup lang="ts">
import { POINTS_PER_STAR } from '@/types/training'

defineProps<{ scoreRate: number | null; points: number | null; difficulty: number | null }>()
</script>

<style scoped>
.challenge-score { display: flex; flex-wrap: wrap; align-items: baseline; gap: 4px 6px; margin: 0 0 12px; padding: 10px 14px;
  border-radius: var(--radius-sm); background: var(--info-soft); font-size: 14px; color: var(--fg); }
.challenge-score a { margin-left: auto; color: var(--accent); font-size: 13px; }
</style>
