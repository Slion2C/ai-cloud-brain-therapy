<template>
  <div class="today-page">
    <header class="today-header">
      <div>
        <span class="eyebrow">CLINICAL OVERVIEW</span>
        <h1>今日接诊概览</h1>
        <p>{{ dateLabel }} · {{ roleLabel }}</p>
      </div>
      <router-link class="btn btn-primary" to="/workbench">进入接诊工作台</router-link>
    </header>

    <section class="overview-strip" aria-label="今日接诊统计">
      <div><span>待接诊</span><strong>{{ stats.pendingCount }}</strong><small>位患者</small></div>
      <div><span>接诊中</span><strong>{{ stats.inProgressCount }}</strong><small>位患者</small></div>
      <div><span>已完成</span><strong>{{ stats.completedCount }}</strong><small>位患者</small></div>
      <div class="danger-stat"><span>高风险</span><strong>{{ stats.highRiskCount }}</strong><small>需优先关注</small></div>
    </section>

    <div class="overview-grid">
      <section class="overview-section">
        <div class="section-heading"><div><span class="eyebrow">QUEUE</span><h2>接诊队列</h2></div><router-link to="/patient-list" class="section-link">完整队列 →</router-link></div>
        <div class="patient-list">
          <router-link v-for="patient in queuePreview" :key="patient.registrationId" class="overview-patient" :to="'/workbench?registrationId=' + patient.registrationId">
            <span class="overview-avatar" :class="riskClass(patient.riskLevel)">{{ patient.patientName.slice(0, 1) }}</span>
            <span class="overview-patient-main"><strong>{{ patient.patientName }}</strong><span>{{ patient.queueNo }} · {{ patient.chiefComplaint }}</span></span>
            <span class="status-tag" :class="statusClass(patient.status)">{{ patient.statusText }}</span>
          </router-link>
          <div v-if="!queuePreview.length" class="overview-empty">今天暂无候诊患者</div>
        </div>
      </section>

      <section class="overview-section">
        <div class="section-heading"><div><span class="eyebrow">AI REVIEW</span><h2>待确认事项</h2></div><span class="section-count">{{ aiReviewCount }}</span></div>
        <div class="review-list">
          <div class="review-row"><span class="review-icon accent">✦</span><div><strong>AI 病历草稿</strong><p>{{ aiReviewCount }} 个会话等待医生确认</p></div><router-link to="/workbench">处理</router-link></div>
          <div class="review-row"><span class="review-icon warning">!</span><div><strong>高风险提醒</strong><p>{{ stats.highRiskCount }} 位患者需要优先核对</p></div><router-link to="/workbench?risk=high">查看</router-link></div>
          <div class="review-row"><span class="review-icon info">↗</span><div><strong>检查 / 检验结果</strong><p>结果摘要会在接诊副驾中自动更新</p></div><router-link to="/orders">查看</router-link></div>
        </div>
      </section>
    </div>

    <section class="attention-section">
      <div class="section-heading"><div><span class="eyebrow">ATTENTION</span><h2>优先关注</h2></div><span class="muted">根据当前候诊和 AI 提醒排序</span></div>
      <div class="attention-grid">
        <article v-for="patient in highRiskPatients" :key="patient.registrationId" class="attention-row">
          <span class="attention-mark">!</span>
          <div><strong>{{ patient.patientName }} · {{ patient.chiefComplaint }}</strong><p>{{ patient.statusText }} · 建议进入接诊工作台核对风险提醒</p></div>
          <router-link class="btn btn-secondary btn-sm" :to="'/workbench?registrationId=' + patient.registrationId">立即处理</router-link>
        </article>
        <div v-if="!highRiskPatients.length" class="overview-empty">当前没有需要优先处理的患者</div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import type { QueuePatient, TodayStatistics } from '@/types'
import { useRole } from '@/composables/useRole'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
import { useDoctorAuth } from '@/composables/useDoctorAuth'
import { useConsultationCopilot } from '@/composables/useConsultationCopilot'

const { roleLabel } = useRole()
const { fetchDoctorPatientQueue } = useDoctorPatient()
const { fetchDoctorTodayStatistics } = useDoctorAuth()
const copilot = useConsultationCopilot()
const queue = ref<QueuePatient[]>([])
const stats = ref<TodayStatistics>({ pendingCount: 0, inProgressCount: 0, completedCount: 0, highRiskCount: 0 })
const dateLabel = new Intl.DateTimeFormat('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'short' }).format(new Date())
const queuePreview = computed(() => queue.value.filter(patient => patient.status !== 'COMPLETED').slice(0, 6))
const highRiskPatients = computed(() => queue.value.filter(patient => patient.riskLevel.includes('高') && patient.status !== 'COMPLETED'))
const aiReviewCount = computed(() => queue.value.filter(patient => !!copilot.sessions[patient.patientId]?.draft && copilot.sessions[patient.patientId].draft?.status !== 'CONFIRMED').length || queue.value.filter(patient => patient.status !== 'COMPLETED').length)
function riskClass(value: string) { return value.includes('高') ? 'high' : value.includes('中') ? 'mid' : 'low' }
function statusClass(value: string) { return value.includes('IN_PROGRESS') || value.includes('就诊') ? 'treating' : value.includes('COMPLETED') || value.includes('完成') ? 'done' : 'wait' }
onMounted(async () => {
  const [queueResult, statsResult] = await Promise.allSettled([fetchDoctorPatientQueue(), fetchDoctorTodayStatistics()])
  if (queueResult.status === 'fulfilled') queue.value = queueResult.value
  if (statsResult.status === 'fulfilled') stats.value = statsResult.value
})
</script>

<style scoped>
.today-page { max-width: 1180px; margin: 0 auto; }
.today-header,.section-heading,.review-row,.overview-patient,.attention-row { display:flex; align-items:center; justify-content:space-between; gap:14px; }
.today-header { align-items:flex-end; margin-bottom:20px; }
.eyebrow { color:var(--muted); font:600 10px/1.2 var(--font-mono); letter-spacing:.08em; }
.today-header h1 { margin-top:7px; font:700 24px/1.2 var(--font-display); }
.today-header p { margin-top:6px; color:var(--muted); font-size:12px; }
.overview-strip { display:grid; grid-template-columns:repeat(4,1fr); gap:1px; margin-bottom:20px; border:1px solid var(--border); border-radius:12px; overflow:hidden; background:var(--border); }
.overview-strip div { display:grid; gap:6px; padding:16px 18px; background:var(--surface); }
.overview-strip span,.overview-strip small { color:var(--muted); font-size:11px; }
.overview-strip strong { font:700 28px/1 var(--font-mono); }
.overview-strip .danger-stat strong { color:var(--danger); }
.overview-grid { display:grid; grid-template-columns:1.35fr 1fr; gap:20px; }
.overview-section,.attention-section { border:1px solid var(--border); border-radius:12px; background:var(--surface); overflow:hidden; }
.section-heading { align-items:flex-start; padding:16px 18px 12px; border-bottom:1px solid var(--border); }
.section-heading h2 { margin-top:6px; font:700 15px/1.2 var(--font-display); }
.section-link { color:var(--accent); font-size:11px; }
.section-count { min-width:24px; height:24px; display:grid; place-items:center; border-radius:50%; background:var(--accent-soft); color:var(--accent); font:700 11px/1 var(--font-mono); }
.patient-list,.review-list,.attention-grid { padding:4px 18px 10px; }
.overview-patient { padding:11px 0; justify-content:flex-start; border-bottom:1px solid var(--border); }
.overview-patient:last-child { border-bottom:0; }
.overview-avatar { width:31px; height:31px; display:grid; place-items:center; flex:0 0 auto; border-radius:50%; font-weight:700; font-size:12px; }
.overview-avatar.high { background:var(--danger-soft); color:var(--danger); }
.overview-avatar.mid { background:var(--warning-soft); color:var(--warning); }
.overview-avatar.low { background:var(--success-soft); color:var(--success); }
.overview-patient-main { display:grid; min-width:0; flex:1; gap:3px; }
.overview-patient-main strong { font-size:12px; }
.overview-patient-main span { overflow:hidden; color:var(--muted); font-size:11px; text-overflow:ellipsis; white-space:nowrap; }
.status-tag { padding:3px 7px; border-radius:999px; font-size:10px; white-space:nowrap; }
.status-tag.wait { background:var(--warning-soft); color:var(--warning); }
.status-tag.treating { background:var(--info-soft); color:var(--info); }
.status-tag.done { background:var(--success-soft); color:var(--success); }
.review-list { display:grid; gap:0; }
.review-row { justify-content:flex-start; padding:13px 0; border-bottom:1px solid var(--border); }
.review-row:last-child { border-bottom:0; }
.review-row > div { min-width:0; flex:1; }
.review-row strong { font-size:12px; }
.review-row p { margin-top:3px; color:var(--muted); font-size:11px; }
.review-row a { color:var(--accent); font-size:11px; }
.review-icon { width:27px; height:27px; display:grid; place-items:center; flex:0 0 auto; border-radius:8px; font-weight:700; }
.review-icon.accent { background:var(--accent-soft); color:var(--accent); }
.review-icon.warning { background:var(--warning-soft); color:var(--warning); }
.review-icon.info { background:var(--info-soft); color:var(--info); }
.attention-section { margin-top:20px; }
.attention-section .section-heading { align-items:center; }
.muted { color:var(--muted); font-size:11px; }
.attention-grid { display:grid; gap:0; }
.attention-row { justify-content:flex-start; padding:13px 0; border-bottom:1px solid var(--border); }
.attention-row:last-child { border-bottom:0; }
.attention-row > div { min-width:0; flex:1; }
.attention-row strong { font-size:12px; }
.attention-row p { margin-top:3px; color:var(--muted); font-size:11px; }
.attention-mark { width:24px; height:24px; display:grid; place-items:center; flex:0 0 auto; border-radius:50%; background:var(--danger-soft); color:var(--danger); font-weight:700; }
.overview-empty { padding:24px 0; color:var(--muted); text-align:center; font-size:12px; }
@media (max-width:820px) { .today-header { align-items:flex-start; flex-direction:column; } .overview-strip { grid-template-columns:repeat(2,1fr); } .overview-grid { grid-template-columns:1fr; } }
</style>
