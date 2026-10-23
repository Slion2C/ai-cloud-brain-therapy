<template>
  <section class="dialogue" aria-labelledby="dialogue-title">
    <header class="dialogue-head">
      <div>
        <span class="eyebrow">DE-IDENTIFIED CLINICAL DIALOGUE</span>
        <h3 id="dialogue-title">医患对话记录</h3>
      </div>
      <span class="privacy-tag">已脱敏 · 内部教学</span>
    </header>

    <div class="basics" aria-label="患者基本资料">
      <span>年龄：{{ record.age ?? '—' }}{{ record.age != null ? ' 岁' : '' }}</span>
      <span>性别：{{ record.gender || '—' }}</span>
      <span>过敏史：{{ record.allergyHistory || '无' }}</span>
    </div>
    <p v-if="record.triageSummary" class="triage-note"><strong>AI 分诊摘要</strong> {{ record.triageSummary }} <small>仅供参考，不参与评分</small></p>
    <p v-if="record.teachingSummary" class="triage-note"><strong>脱敏问诊摘要</strong> {{ record.teachingSummary }}</p>

    <ol class="transcript" aria-label="医患对话">
      <li v-for="(line, index) in lines" :key="`${line.role}-${index}`" class="line" :class="line.role">
        <span class="avatar" aria-hidden="true">{{ line.role === 'patient' ? '患' : '医' }}</span>
        <div class="bubble-wrap">
          <span class="speaker">{{ line.role === 'patient' ? '患者' : '医生' }}</span>
          <p class="bubble">{{ line.text }}</p>
        </div>
      </li>
    </ol>

    <p v-if="!lines.length" class="empty">当前病例暂未提供可展示的对话内容。</p>
    <div class="challenge-note" role="note">
      <strong>真实病例挑战</strong>
      <span>请从对话中的症状、时间线和查体线索形成首要诊断，补充至少一个鉴别方向和下一步计划。系统不会主动标出关键线索。</span>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ConsultContent, ConsultQuestion } from '@/types/training'

const props = defineProps<{ record: ConsultContent; questions?: ConsultQuestion[] | null }>()

const lines = computed(() => {
  const out: { role: 'patient' | 'doctor'; text: string }[] = []
  const add = (role: 'patient' | 'doctor', value: string | null | undefined) => {
    const text = value?.trim()
    if (text) out.push({ role, text })
  }
  add('patient', props.record.chiefComplaint)
  const questions = props.questions ?? props.record.questions ?? []
  if (!questions.length) {
    add('patient', props.record.presentIllness)
    add('patient', props.record.pastHistory)
    add('doctor', props.record.physicalExam ? `查体：${props.record.physicalExam}` : null)
  }
  for (const question of questions) {
    add('doctor', question.prompt)
    add('patient', question.answer)
  }
  return out
})
</script>

<style scoped>
.dialogue { overflow: hidden; border: 1px solid var(--border); border-radius: var(--radius-md); background: var(--surface); }
.dialogue-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding: 16px; border-bottom: 1px solid var(--border); }
.eyebrow { color: var(--muted); font: 600 10px/1.2 var(--font-mono); letter-spacing: .08em; }
h3 { margin: 5px 0 0; font-size: 17px; }
.privacy-tag { flex-shrink: 0; padding: 4px 8px; border-radius: 999px; background: var(--success-soft); color: var(--success); font-size: 11px; }
.basics { display: flex; flex-wrap: wrap; gap: 10px 18px; padding: 11px 16px; color: var(--muted); font-size: 13px; background: var(--bg-soft, var(--accent-bg)); }
.triage-note { margin: 12px 16px 0; padding: 8px 10px; border-radius: 8px; background: var(--accent-soft); line-height: 1.6; font-size: 13px; }
.triage-note small { margin-left: 6px; color: var(--muted); }
.transcript { display: flex; flex-direction: column; gap: 14px; margin: 0; padding: 18px 16px; list-style: none; }
.line { display: flex; align-items: flex-start; gap: 9px; max-width: 86%; }
.line.patient { align-self: flex-start; }
.line.doctor { align-self: flex-end; flex-direction: row-reverse; text-align: right; }
.avatar { display: grid; place-items: center; width: 28px; height: 28px; flex: 0 0 28px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); font-size: 12px; font-weight: 700; }
.doctor .avatar { background: var(--info-soft, var(--accent-soft)); color: var(--info, var(--accent)); }
.bubble-wrap { min-width: 0; }
.speaker { display: block; margin: 0 4px 3px; color: var(--muted); font-size: 11px; }
.bubble { margin: 0; padding: 9px 12px; border: 1px solid var(--border); border-radius: 12px; background: var(--bg, var(--surface)); color: var(--fg); font-size: 14px; line-height: 1.75; white-space: pre-wrap; text-align: left; }
.doctor .bubble { border-color: color-mix(in srgb, var(--accent) 35%, var(--border)); background: var(--accent-soft); }
.empty { margin: 0; padding: 20px 16px; color: var(--muted); font-size: 13px; }
.challenge-note { display: flex; flex-direction: column; gap: 3px; margin: 0 16px 16px; padding: 10px 12px; border-left: 3px solid var(--accent); background: var(--accent-soft); font-size: 13px; line-height: 1.6; }
.challenge-note strong { color: var(--accent); }
@media (max-width: 640px) {
  .dialogue-head { flex-direction: column; }
  .line { max-width: 94%; }
}
</style>
