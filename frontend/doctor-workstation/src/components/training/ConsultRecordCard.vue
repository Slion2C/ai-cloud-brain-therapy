<template>
  <section class="consult" aria-label="问诊记录">
    <p class="basics">
      <span>年龄：{{ record.age ?? '—' }}{{ record.age != null ? ' 岁' : '' }}</span>
      <span>性别：{{ record.gender || '—' }}</span>
      <span>过敏史：{{ record.allergyHistory || '无' }}</span>
    </p>
    <p v-if="record.triageSummary" class="triage-note"><strong>AI 分诊摘要</strong> {{ record.triageSummary }} <small>仅供参考，不参与评分</small></p>
    <p v-if="record.teachingSummary" class="triage-note"><strong>脱敏问诊摘要</strong> {{ record.teachingSummary }}</p>
    <dl>
      <template v-for="row in rows" :key="row.label">
        <dt>{{ row.label }}</dt>
        <dd>{{ row.value || '未记录' }}</dd>
      </template>
    </dl>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ConsultContent } from '@/types/training'

const props = defineProps<{ record: ConsultContent }>()

const rows = computed(() => [
  { label: '主诉', value: props.record.chiefComplaint },
  { label: '现病史', value: props.record.presentIllness },
  { label: '既往史', value: props.record.pastHistory },
  { label: '体格检查', value: props.record.physicalExam },
// In active questioning the narrative is withheld until submission, so only show what the server sent.
].filter(row => row.value || !props.record.questions?.length))
</script>

<style scoped>
.consult { font-size: 14px; }
.basics { display: flex; flex-wrap: wrap; gap: 16px; margin: 0 0 10px; color: var(--muted); font-size: 13px; }
.triage-note { margin: 0 0 12px; padding: 8px 10px; border-radius: 8px; background: var(--accent-soft); color: var(--fg); line-height: 1.6; }
.triage-note small { margin-left: 6px; color: var(--muted); }
dl { display: grid; grid-template-columns: 88px 1fr; gap: 8px 12px; margin: 0; }
dt { color: var(--muted); font-size: 13px; }
dd { margin: 0; line-height: 1.7; white-space: pre-wrap; }
</style>
