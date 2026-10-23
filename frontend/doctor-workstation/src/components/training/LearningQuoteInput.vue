<template>
  <fieldset class="quote-input" :disabled="disabled">
    <legend>{{ label }}</legend>
    <select :value="modelValue.sourceId" :aria-label="`${label}来源`" @change="changeSource(($event.target as HTMLSelectElement).value)">
      <option value="">选择原文来源</option>
      <option v-for="source in choices" :key="source.id" :value="source.id">{{ source.label }}</option>
    </select>
    <textarea :value="modelValue.text" :aria-label="`${label}引文`" rows="2" maxlength="1000" @input="update({ ...modelValue, text: ($event.target as HTMLTextAreaElement).value })" />
    <details v-if="selected">
      <summary>原文 · {{ selected.label }}</summary>
      <p ref="sourceText">{{ selected.text }}</p>
      <button v-if="!disabled" type="button" @click="useSelection">引用选中文本</button>
    </details>
    <span v-if="modelValue.text && !valid" class="invalid" role="status">引文需与所选原文中的连续文字一致</span>
  </fieldset>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import type { ReviewQuote, ReviewSource } from '@/types/training'
const props = defineProps<{ modelValue: ReviewQuote; sources: ReviewSource[]; label: string; kind?: 'CASE' | 'STUDENT'; sourceId?: string; disabled?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [value: ReviewQuote] }>()
const sourceText = ref<HTMLElement>()
const choices = computed(() => props.sources.filter(s => (!props.kind || s.kind === props.kind) && (!props.sourceId || s.id === props.sourceId)))
const selected = computed(() => choices.value.find(s => s.id === props.modelValue.sourceId))
const valid = computed(() => !!selected.value?.text.includes(props.modelValue.text))
const update = (value: ReviewQuote) => emit('update:modelValue', value)
function changeSource(sourceId: string) { update({ sourceId, text: '' }) }
function useSelection() {
  const selection = window.getSelection()
  if (!selection?.anchorNode || !selection.focusNode || !sourceText.value?.contains(selection.anchorNode) || !sourceText.value.contains(selection.focusNode)) return
  const text = selection.toString().trim()
  if (text && text.length <= 1000 && selected.value?.text.includes(text)) update({ sourceId: props.modelValue.sourceId, text })
}
</script>
<style scoped>
.quote-input { border: 0; padding: 0; margin: 0; min-width: 0; display: flex; flex-direction: column; gap: 6px; }
legend { font-size: 12px; color: var(--muted); margin-bottom: 5px; }
select, textarea { width: 100%; min-width: 0; box-sizing: border-box; font: inherit; font-size: 13px; color: var(--fg); background: var(--surface); border: 1px solid var(--border); border-radius: 4px; padding: 7px; }
textarea { resize: vertical; line-height: 1.6; }
details { font-size: 12px; }
summary { cursor: pointer; color: var(--accent); }
p { white-space: pre-wrap; overflow-wrap: anywhere; max-height: 220px; overflow-y: auto; padding: 8px 0; margin: 0; line-height: 1.8; }
button { font: inherit; cursor: pointer; }
.invalid { color: #8a651e; font-size: 12px; }
</style>
