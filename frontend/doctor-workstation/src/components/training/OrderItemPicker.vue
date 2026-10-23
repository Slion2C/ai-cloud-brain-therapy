<template>
  <div class="picker">
    <label class="search">搜索项目
      <input v-model="query" type="search" placeholder="输入名称或类别" :disabled="disabled" />
    </label>
    <p class="small">已选 {{ modelValue.length }} 项</p>
    <section v-for="g in groups" :key="g.label" class="group" :aria-label="g.label">
      <h4>{{ g.label }}</h4>
      <ul>
        <li v-for="o in g.items" :key="o.code" :class="{ picked: isPicked(o.code) }">
          <label class="item">
            <input type="checkbox" :checked="isPicked(o.code)" :disabled="disabled" @change="toggle(o.code)" />
            <span class="box" aria-hidden="true"></span>
            <span class="name">{{ o.name }}</span>
          </label>
          <input v-if="isPicked(o.code)" class="reason" :value="reasonOf(o.code)" maxlength="100" :disabled="disabled"
            :aria-label="`${o.name} 的开单理由`" placeholder="一句理由（选填）" @input="setReason(o.code, ($event.target as HTMLInputElement).value)" />
        </li>
      </ul>
    </section>
    <p v-if="!groups.length" class="small">没有匹配的项目。</p>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import type { OrderOption, OrderPick } from '@/types/training'

const props = defineProps<{ options: OrderOption[]; modelValue: OrderPick[]; disabled?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [picks: OrderPick[]] }>()

const query = ref('')

const groups = computed(() => {
  const q = query.value.trim()
  const map = new Map<string, OrderOption[]>()
  for (const o of props.options) {
    if (q && !o.name.includes(q) && !(o.category || '').includes(q)) continue
    const label = `${o.kind === 'EXAM' ? '检查' : '检验'} · ${o.category || '其他'}`
    map.set(label, [...(map.get(label) || []), o])
  }
  return [...map.entries()].map(([label, items]) => ({ label, items }))
})

function isPicked(code: string) { return props.modelValue.some(p => p.code === code) }
function reasonOf(code: string) { return props.modelValue.find(p => p.code === code)?.reason || '' }
function toggle(code: string) {
  emit('update:modelValue', isPicked(code) ? props.modelValue.filter(p => p.code !== code) : [...props.modelValue, { code, reason: null }])
}
function setReason(code: string, reason: string) {
  emit('update:modelValue', props.modelValue.map(p => p.code === code ? { ...p, reason: reason || null } : p))
}
</script>

<style scoped>
.picker { display: flex; flex-direction: column; gap: 8px; }
.search { display: flex; flex-direction: column; gap: 4px; font-size: 13px; color: var(--muted); max-width: 320px; }
input { height: 32px; padding: 0 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); font: inherit; font-size: 14px; background: var(--surface); color: var(--fg); }
input:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.small { margin: 0; font-size: 12px; color: var(--muted); }
.group h4 { margin: 6px 0; font-size: 13px; color: var(--muted); }
/* 每个项目是一张可勾选的卡片；原生 checkbox 只做视觉隐藏，键盘和读屏照常可用 */
ul { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(auto-fill, minmax(200px, 1fr)); gap: 8px; }
li { display: flex; flex-direction: column; gap: 8px; padding: 0; border: 1px solid var(--border); border-radius: var(--radius-sm);
  background: var(--surface); transition: border-color 0.15s, background 0.15s; }
li:hover:not(:has(input:disabled)) { border-color: var(--accent); }
li.picked { border-color: var(--accent); background: var(--accent-light); }
li:has(.item input:focus-visible) { outline: 2px solid var(--accent); outline-offset: 1px; }
.item { position: relative; display: flex; align-items: center; gap: 8px; padding: 9px 12px; font-size: 14px; cursor: pointer; }
.item input { position: absolute; opacity: 0; width: 1px; height: 1px; margin: 0; }
.item:has(input:disabled) { cursor: not-allowed; opacity: 0.75; }
.box { flex-shrink: 0; display: grid; place-items: center; width: 16px; height: 16px; border: 1.5px solid var(--border); border-radius: 4px;
  background: var(--surface); color: #fff; font-size: 11px; line-height: 1; }
.item:has(input:checked) .box { border-color: var(--accent); background: var(--accent); }
.item:has(input:checked) .box::after { content: '✓'; }
.item:has(input:checked) .name { color: var(--accent); font-weight: 600; }
.name { min-width: 0; overflow-wrap: anywhere; }
.reason { margin: 0 10px 10px; width: calc(100% - 20px); box-sizing: border-box; font-size: 13px; }
</style>
