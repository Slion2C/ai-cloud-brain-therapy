<template>
  <!-- Optional structured code next to the written diagnosis. Codes come only from the imported ICD-10 dictionary. -->
  <div class="code-picker">
    <label :for="inputId">诊断编码（选填）</label>
    <div class="row">
      <input :id="inputId" v-model="query" type="search" autocomplete="off" placeholder="输入编码或名称检索 ICD-10" role="combobox"
        :aria-expanded="open" :aria-controls="listId" aria-autocomplete="list" @input="search" @keydown.escape="open = false" />
      <span v-if="modelValue" class="chosen">{{ modelValue.code }} {{ modelValue.name }}
        <button type="button" class="clear" aria-label="清除诊断编码" @click="$emit('update:modelValue', null)">×</button>
      </span>
    </div>
    <ul v-if="open && results.length" :id="listId" class="results" role="listbox">
      <li v-for="c in results" :key="c.code" role="option" :aria-selected="modelValue?.code === c.code">
        <button type="button" @click="choose(c)">{{ c.code }} {{ c.name }}</button>
      </li>
    </ul>
    <p v-else-if="open && searched && !results.length" class="hint" role="status">
      {{ empty ? '编码字典尚未导入，请联系管理员导入官方 ICD-10 文件。' : '没有匹配的编码。' }}
    </p>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { searchDiagnosisCodes, type DiagnosisCode } from '@/api/client'

defineProps<{ modelValue: DiagnosisCode | null }>()
const emit = defineEmits<{ 'update:modelValue': [value: DiagnosisCode | null] }>()
const uid = Math.random().toString(36).slice(2, 8)
const inputId = `dx-code-${uid}`, listId = `dx-code-list-${uid}`
const query = ref(''), results = ref<DiagnosisCode[]>([]), open = ref(false), searched = ref(false), empty = ref(false)
let timer: ReturnType<typeof setTimeout> | undefined

function search() {
  clearTimeout(timer)
  const q = query.value.trim()
  if (!q) { results.value = []; open.value = false; return }
  timer = setTimeout(async () => {
    try {
      results.value = await searchDiagnosisCodes(q)
      // An empty answer to a one-letter query means there is no dictionary at all.
      empty.value = !results.value.length && /^[A-Za-z]$/.test(q)
    } catch { results.value = [] }
    searched.value = true; open.value = true
  }, 250)
}
function choose(c: DiagnosisCode) {
  emit('update:modelValue', c)
  query.value = ''; results.value = []; open.value = false
}
</script>

<style scoped>
.code-picker { display: flex; flex-direction: column; gap: 4px; position: relative; font-size: 12px; }
.code-picker label { color: var(--muted); }
.row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
input { flex: 1; min-width: 180px; height: 30px; padding: 0 8px; border: 1px solid var(--border); border-radius: 6px; background: var(--surface); color: var(--fg); font: inherit; }
input:focus-visible, button:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.chosen { display: inline-flex; align-items: center; gap: 4px; padding: 2px 8px; border-radius: 999px; background: var(--accent-soft); color: var(--accent); }
.clear { border: 0; background: none; color: inherit; cursor: pointer; font-size: 14px; line-height: 1; }
.results { position: absolute; top: 100%; left: 0; right: 0; z-index: 10; max-height: 220px; overflow: auto; margin: 2px 0 0; padding: 4px; list-style: none;
  border: 1px solid var(--border); border-radius: 6px; background: var(--surface); box-shadow: 0 6px 16px rgba(0,0,0,.08); }
.results button { width: 100%; padding: 6px 8px; border: 0; background: none; text-align: left; color: var(--fg); cursor: pointer; font: inherit; }
.results button:hover { background: var(--accent-light); }
.hint { margin: 0; color: var(--muted); }
</style>
