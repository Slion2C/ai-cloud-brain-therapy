<template>
  <section class="case-shell" :class="{ wide: hasAside }">
    <router-link :to="backTo" class="back">← 返回{{ track ? TRAINING_TRACK_LABEL[track] : '实训挑战' }}</router-link>
    <div v-if="error" class="error-row">
      <p class="error" role="alert">{{ error }}</p>
      <button v-if="!ready" type="button" :disabled="loading" @click="emit('retry')">重试</button>
    </div>
    <div v-if="loading && !ready" class="skeleton" role="status">
      <span class="sr-only">正在加载案例…</span>
      <i class="bar short" /><i class="bar" /><i class="block" />
    </div>

    <template v-if="ready">
      <header class="head">
        <span class="code">{{ code }}</span>
        <h2>{{ title }}</h2>
        <slot name="meta" />
      </header>
      <div class="body">
        <div class="main"><slot /></div>
        <aside v-if="hasAside" class="aside" aria-label="AI 助教"><slot name="aside" /></aside>
      </div>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { TRAINING_TRACK_LABEL } from '@/types/training'
import type { TrainingTrack } from '@/types/training'

const props = defineProps<{
  track?: TrainingTrack | null; code?: string; title?: string
  /** The case has been loaded at least once. */
  ready: boolean; loading: boolean; error: string; hasAside?: boolean
}>()
const emit = defineEmits<{ retry: [] }>()

// Back to the column the case belongs to; CLINICAL is the list's default tab.
const backTo = computed(() => props.track && props.track !== 'CLINICAL' ? { path: '/training', query: { tab: props.track } } : '/training')
</script>

<style scoped>
.case-shell { max-width: 1000px; margin: 0 auto; display: flex; flex-direction: column; gap: 14px; }
.case-shell.wide { max-width: 1360px; }
.back { display: inline-flex; align-items: center; height: 30px; padding: 0 12px; border-radius: 999px; border: 1px solid var(--border);
  background: var(--surface); color: var(--muted); font-size: 13px; align-self: flex-start; text-decoration: none; transition: color 0.15s, border-color 0.15s; }
.back:hover { color: var(--accent); border-color: var(--accent); text-decoration: none; }
.head { padding: 18px 22px; border: 1px solid var(--border); border-radius: var(--radius-lg);
  background: linear-gradient(135deg, var(--accent-bg) 0%, var(--surface) 70%); min-width: 0; }
.head :deep(h2), .head h2 { margin: 4px 0 6px; font-size: 21px; letter-spacing: -0.01em; }
.head :deep(.meta) { margin: 0; font-size: 13px; color: var(--muted); overflow-wrap: anywhere; }
.code { display: inline-block; font-family: var(--font-mono); font-size: 12px; padding: 1px 8px; border-radius: 999px; background: var(--accent-soft); color: var(--accent); }
.body { display: flex; flex-direction: column; gap: 14px; }
.main { display: flex; flex-direction: column; gap: 14px; min-width: 0; }
.aside { min-width: 0; }
@media (min-width: 1200px) {
  .wide .body { display: grid; grid-template-columns: minmax(0, 1fr) 380px; align-items: start; }
  .wide .aside { position: sticky; top: 0; max-height: calc(100vh - var(--topnav-h) - 40px); overflow-y: auto; }
}
.error-row { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.error { color: var(--danger); margin: 0; }
button { height: 32px; padding: 0 12px; border: 1px solid var(--border); border-radius: var(--radius-sm); background: var(--surface); color: var(--fg); cursor: pointer; }
button:disabled { opacity: 0.55; cursor: not-allowed; }
button:focus-visible, .back:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.skeleton { display: flex; flex-direction: column; gap: 10px; }
.skeleton i { display: block; border-radius: var(--radius-sm); background: linear-gradient(90deg, var(--border) 25%, var(--surface) 50%, var(--border) 75%); background-size: 200% 100%; animation: shimmer 1.4s infinite; }
.skeleton .bar { height: 16px; width: 60%; }
.skeleton .bar.short { width: 25%; }
.skeleton .block { height: 180px; }
@keyframes shimmer { from { background-position: 200% 0; } to { background-position: -200% 0; } }
@media (max-width: 640px) { .head { padding: 14px 16px; } .head h2 { font-size: 18px; } }
@media (prefers-reduced-motion: reduce) { .skeleton i { animation: none; } }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
</style>
