<template>
  <span class="stars" role="img" :aria-label="value ? `难度 ${value} 星` : '未定级'">
    <template v-if="value"><span aria-hidden="true" class="on">{{ '★'.repeat(value) }}</span><span aria-hidden="true" class="off">{{ '★'.repeat(5 - value) }}</span></template>
    <span v-else aria-hidden="true" class="n">未定级</span>
  </span>
</template>

<script setup lang="ts">
defineProps<{ value: number | null }>()
</script>

<style scoped>
.stars { display: inline-flex; align-items: baseline; gap: 1px; white-space: nowrap; font-size: 13px; }
.on { color: var(--warning); letter-spacing: 1px; }
.off { color: var(--border); letter-spacing: 1px; }
.n { margin-left: 6px; font-size: 12px; color: var(--muted); }
</style>
