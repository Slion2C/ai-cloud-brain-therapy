<template>
  <!-- The knowledge an AI answer was built on. Unreviewed entries say so; nothing is presented as more authoritative than it is. -->
  <details v-if="refs?.length" class="refs">
    <summary>参考依据（{{ refs.length }} 条）</summary>
    <ul>
      <li v-for="r in refs" :key="`${r.kind}-${r.id}-${r.title}`">
        <span class="title">{{ r.title }}</span>
        <span class="meta">{{ r.source || '来源未记录' }}<template v-if="r.version"> · {{ r.version }}</template></span>
        <span class="status" :class="r.reviewStatus === 'REVIEWED' ? 'ok' : 'pending'">{{ REVIEW_LABEL[r.reviewStatus] || '未经医学审核' }}</span>
      </li>
    </ul>
  </details>
  <p v-else-if="showEmpty" class="refs-empty">本次回答未检索到知识库依据，内容来自模型的通用知识，请以医生意见为准。</p>
</template>

<script setup lang="ts">
import type { KnowledgeRef } from '@/types'

defineProps<{ refs?: KnowledgeRef[] | null; showEmpty?: boolean }>()
const REVIEW_LABEL: Record<string, string> = { REVIEWED: '已经医学审核', UNREVIEWED: '未经医学审核', EXPIRED: '待复审' }
</script>

<style scoped>
.refs { margin-top: 10px; font-size: 12px; color: var(--muted, #5f6b7a); }
.refs summary { cursor: pointer; color: var(--accent, #2563eb); }
.refs summary:focus-visible { outline: 2px solid var(--accent, #2563eb); outline-offset: 2px; }
.refs ul { list-style: none; margin: 8px 0 0; padding: 0; display: flex; flex-direction: column; gap: 6px; }
.refs li { display: flex; flex-wrap: wrap; align-items: center; gap: 6px; }
.title { color: var(--fg, #1f2937); }
.status { padding: 0 6px; border-radius: 999px; }
.status.ok { background: var(--success-soft, #e7f6ec); color: var(--success, #15803d); }
.status.pending { background: var(--warning-soft, #fff4e5); color: var(--warning, #b45309); }
.refs-empty { margin: 10px 0 0; font-size: 12px; color: var(--muted, #5f6b7a); }
</style>
