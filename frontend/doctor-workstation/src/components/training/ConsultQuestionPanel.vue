<template>
  <section class="questions" aria-label="问诊与查体">
    <p class="small">
      <template v-if="!submitted">点击问题向患者提问或做查体，只会看到你问过的回答。问得越准越好，关键问题漏问会在提交后指出。</template>
      <template v-else>灰色为你没有问到的内容；标「关键」的是教师认为必须问到的问题。</template>
      已问 {{ asked.length }} / {{ questions.length }} 项
    </p>
    <div v-for="group in groups" :key="group.category" class="group">
      <h4>{{ group.category }}</h4>
      <ul>
        <li v-for="q in group.items" :key="q.id" :class="{ asked: isAsked(q.id), missed: submitted && isKey(q.id) && !isAsked(q.id) }">
          <button v-if="!submitted && !isAsked(q.id)" type="button" class="ask" :disabled="busy" @click="emit('ask', q.id)">{{ q.prompt }}</button>
          <span v-else class="prompt">{{ q.prompt }}</span>
          <span v-if="submitted && isKey(q.id)" class="tag">关键</span>
          <span v-if="submitted && isAsked(q.id)" class="tag soft">第 {{ asked.indexOf(q.id) + 1 }} 问</span>
          <p v-if="q.answer" class="answer">{{ q.answer }}</p>
        </li>
      </ul>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ConsultQuestion } from '@/types/training'

const props = defineProps<{ questions: ConsultQuestion[]; asked: string[]; keyQuestions?: string[] | null; submitted: boolean; busy: boolean }>()
const emit = defineEmits<{ ask: [id: string] }>()

const groups = computed(() => (['问诊', '查体'] as const)
  .map(category => ({ category, items: props.questions.filter(q => q.category === category) }))
  .filter(g => g.items.length))
const isAsked = (id: string) => props.asked.includes(id)
const isKey = (id: string) => !!props.keyQuestions?.includes(id)
</script>

<style scoped>
.questions { display: flex; flex-direction: column; gap: 10px; }
.small { margin: 0; font-size: 13px; color: var(--muted); }
h4 { margin: 0 0 4px; font-size: 14px; }
ul { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 6px; }
li { padding: 6px 10px; border: 1px solid var(--border); border-radius: var(--radius-sm); font-size: 14px; color: var(--muted); }
li.asked { color: var(--fg); border-color: var(--accent); }
li.missed { border-color: var(--danger); }
.ask { height: auto; min-height: 28px; padding: 2px 10px; border: 1px dashed var(--accent); border-radius: var(--radius-sm); background: var(--surface); color: var(--accent); cursor: pointer; text-align: left; font: inherit; }
.ask:disabled { opacity: 0.55; cursor: not-allowed; }
.ask:focus-visible { outline: 2px solid var(--accent); outline-offset: 1px; }
.prompt { font-weight: 600; }
.tag { margin-left: 8px; font-size: 12px; padding: 0 6px; border-radius: 8px; background: var(--danger-soft, var(--warning-soft)); color: var(--danger); }
.tag.soft { background: var(--accent-soft); color: var(--accent); }
.answer { margin: 4px 0 0; line-height: 1.7; white-space: pre-wrap; }
</style>
