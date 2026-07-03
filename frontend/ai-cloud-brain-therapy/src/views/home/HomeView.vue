<template>
  <div class="home">

    <!-- ═══════════════════ Hero 大屏 ═══════════════════ -->
    <section class="hero" role="banner">
      <div class="hero-bg" aria-hidden="true">
        <div class="hero-glow hero-glow--1"></div>
        <div class="hero-glow hero-glow--2"></div>
      </div>

      <div class="hero-content container">
        <div class="hero-left">
          <div class="hero-eyebrow-row">
            <span class="ai-indicator" title="AI 系统运行中">
              <span class="ai-dot"></span>
              <span class="ai-label">AI 运行中</span>
            </span>
            <p class="hero-eyebrow">AI 智能分诊</p>
          </div>
          <h1 class="hero-headline">快速分诊，<br/>精准就医</h1>
          <p class="hero-desc">完成症状分析，智能推荐科室与医生。<br class="hide-mobile"/></p>
          <router-link to="/triage" class="hero-cta">
            <span class="hero-cta-inner">
              <span>开始分诊</span>
              <svg class="hero-cta-arrow" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" aria-hidden="true">
                <path d="M5 12h14M12 5l7 7-7 7"/>
              </svg>
            </span>
          </router-link>
        </div>

        <div class="hero-right">
          <!-- 加载中 -->
          <div v-if="apptState === 'loading'" class="queue-display queue-loading">
            <div class="spinner" style="margin: 0 auto;"></div>
            <p class="queue-msg">加载就诊信息…</p>
          </div>

          <!-- 有挂号 -->
          <div v-else-if="apptState === 'has'" class="queue-display">
            <p class="queue-label">当前排队</p>
            <div class="queue-number">{{ homeSummary?.latestRegistration?.queueNo || '--' }}</div>
            <div class="queue-stats">
              <div class="queue-stat">
                <span class="queue-stat-value">{{ pendingCount }}</span>
                <span class="queue-stat-label">前面患者</span>
              </div>
              <span class="queue-dot"></span>
              <div class="queue-stat">
                <span class="queue-stat-value">{{ estimatedTime }}</span>
                <span class="queue-stat-label">预计就诊</span>
              </div>
            </div>
            <router-link to="/registration/detail" class="queue-detail-link">
              查看详情
              <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><path d="M5 12h14M12 5l7 7-7 7"/></svg>
            </router-link>
          </div>

          <!-- 空状态 -->
          <div v-else-if="apptState === 'empty'" class="queue-display queue-empty">
            <svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" style="color:var(--border);">
              <rect x="3" y="4" width="18" height="18" rx="2"/><path d="M3 10h18"/><path d="M8 2v4M16 2v4"/>
            </svg>
            <p class="queue-msg">暂无挂号</p>
            <router-link to="/triage" class="btn btn-outline-accent btn-sm" style="margin-top:12px;">去分诊</router-link>
          </div>

          <!-- 错误状态 -->
          <div v-else class="queue-display queue-error">
            <p style="font-size:13px;color:var(--danger);">加载失败</p>
            <button class="btn btn-secondary btn-sm" style="margin-top:8px;" @click="retryLoad">重试</button>
          </div>
        </div>
      </div>

      <!-- 底部过渡弧 -->
      <div class="hero-arc" aria-hidden="true">
        <svg viewBox="0 0 1440 60" preserveAspectRatio="none" fill="var(--bg)">
          <path d="M0,30 Q360,70 720,30 Q1080,-10 1440,30 L1440,60 L0,60 Z"/>
        </svg>
      </div>
    </section>

    <!-- ═══════════════════ 主体：两栏布局 ═══════════════════ -->
    <div class="home-body container">

      <!-- 左栏：就诊动态 -->
      <section class="activity-section" v-animate>
        <h2 class="section-heading">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
            <circle cx="12" cy="12" r="10"/><path d="M12 8v4l3 3"/>
          </svg>
          就诊动态
        </h2>

        <div class="activity-feed">
          <!-- 病历 -->
          <div v-if="latestMedicalRecord" class="activity-item" @click="$router.push('/records/medical')" role="button" tabindex="0"
               @keydown.enter="$router.push('/records/medical')">
            <div class="activity-icon">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
                <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/>
              </svg>
            </div>
            <div class="activity-body">
              <div class="activity-row">
                <span class="activity-title">{{ latestMedicalRecord.diagnosis || '病历记录' }}</span>
                <span class="badge" :class="latestMedicalRecord.aiGenerated ? 'badge-accent' : 'badge-neutral'">
                  {{ latestMedicalRecord.aiGenerated ? 'AI 辅助' : '医生确认' }}
                </span>
              </div>
              <div class="activity-meta">{{ latestMedicalRecord.departmentName }} · {{ formatDate(latestMedicalRecord.visitTime) }}</div>
            </div>
            <svg class="activity-chevron" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true"><path d="M9 18l6-6-6-6"/></svg>
          </div>

          <!-- 处方 -->
          <div v-if="latestPrescription" class="activity-item" @click="$router.push('/records/prescriptions')" role="button" tabindex="0"
               @keydown.enter="$router.push('/records/prescriptions')">
            <div class="activity-icon">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
                <rect x="3" y="3" width="18" height="18" rx="2"/><path d="M9 12h6M12 9v6"/>
              </svg>
            </div>
            <div class="activity-body">
              <div class="activity-row">
                <span class="activity-title">{{ prescriptionTitle }}</span>
                <span class="badge badge-warn">{{ latestPrescription.statusText || '待取药' }}</span>
              </div>
              <div class="activity-meta">{{ latestPrescription.prescriptionNo }} · {{ latestPrescription.doctorName || '' }}</div>
            </div>
            <svg class="activity-chevron" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true"><path d="M9 18l6-6-6-6"/></svg>
          </div>

          <!-- 检查结果 -->
          <div v-if="hasAbnormalResult" class="activity-item activity-item--urgent" @click="$router.push('/records/test-results')" role="button" tabindex="0"
               @keydown.enter="$router.push('/records/test-results')">
            <div class="activity-icon">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
                <path d="M9 5H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2"/><rect x="9" y="3" width="6" height="4" rx="1"/><path d="M9 14l2 2 4-4"/>
              </svg>
            </div>
            <div class="activity-body">
              <div class="activity-row">
                <span class="activity-title activity-title--alert">{{ abnormalResultName }}</span>
                <span class="badge badge-warn">有异常</span>
              </div>
              <div class="activity-meta">{{ abnormalResultSummary }}</div>
            </div>
            <svg class="activity-chevron" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true"><path d="M9 18l6-6-6-6"/></svg>
          </div>

          <!-- 空态 -->
          <div v-if="!latestMedicalRecord && !latestPrescription && !hasAbnormalResult" class="activity-item" style="cursor:default;">
            <div class="activity-body" style="text-align:center;padding:20px 0;">
              <span class="activity-meta">暂无就诊动态</span>
            </div>
          </div>
        </div>

        <router-link to="/records" class="activity-footer">
          查看全部记录
          <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5"><path d="M5 12h14M12 5l7 7-7 7"/></svg>
        </router-link>
      </section>

      <!-- 右栏 -->
      <aside class="home-sidebar">

        <!-- 快捷服务 — 无卡片背景，优先放置 -->
        <section class="quick-section" v-animate style="transition-delay: 0.1s;">
          <h2 class="section-heading section-heading--compact">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
              <circle cx="12" cy="12" r="3"/><path d="M1 12h4M19 12h4M4.22 4.22l2.83 2.83M16.95 16.95l2.83 2.83M12 1v4M12 19v4"/>
            </svg>
            快捷服务
          </h2>
          <div class="action-dock">
            <router-link v-for="item in quickLinks" :key="item.title" :to="item.to" class="action-item" :aria-label="item.title">
              <span class="action-icon" v-html="item.icon"></span>
              <span class="action-label">{{ item.title }}</span>
            </router-link>
          </div>
        </section>

        <!-- 健康概览 -->
        <section class="health-section" v-animate>
          <h2 class="section-heading">
            <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
              <polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/>
            </svg>
            健康概览
          </h2>
          <ul class="health-list">
            <li v-for="m in healthMetrics" :key="m.label" class="health-row">
              <span class="health-row-label">{{ m.label }}</span>
              <span :class="['health-row-value', m.colorClass]">{{ m.value }}</span>
            </li>
          </ul>
        </section>

      </aside>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { storeToRefs } from 'pinia'
import { useHealth } from '@/composables/useHealth'
import { useRecords } from '@/composables/useRecords'
import { useAppStore } from '@/stores/useAppStore'
import type { HomeSummary, MedicalRecordSummary, PrescriptionSummary, ExamResultSummary, LabResultSummary } from '@/types'

const { isLoggedIn } = storeToRefs(useAppStore())
const { getHomeSummary } = useHealth()
const { getMedicalRecordList, getPrescriptionList, getExamResultList, getLabResultList } = useRecords()

function retryLoad() {
  apptState.value = 'loading'
  window.setTimeout(() => { apptState.value = 'has' }, 600)
}

const apptState = ref('loading')
const homeSummary = ref<HomeSummary | null>(null)

// HARDCODED — 无后端 API（前面排队人数）
const pendingCount = ref(3)
// HARDCODED — 无后端 API（预计就诊时间）
const estimatedTime = ref('10:40')

// 就诊动态数据
const medicalRecords = ref<MedicalRecordSummary[]>([])
const prescriptions = ref<PrescriptionSummary[]>([])
const examResults = ref<ExamResultSummary[]>([])
const labResults = ref<LabResultSummary[]>([])

const latestMedicalRecord = computed(() => medicalRecords.value[0] || null)
const latestPrescription = computed(() => prescriptions.value[0] || null)
const prescriptionTitle = computed(() => {
  if (!latestPrescription.value) return ''
  const items = latestPrescription.value.items || []
  if (items.length > 0) {
    return `${items.length} 种药品待取药`
  }
  return '处方记录'
})
const hasAbnormalResult = computed(() => {
  return [...examResults.value, ...labResults.value].some(
    r => r.abnormalFlags && r.abnormalFlags !== '未见明显异常' && r.abnormalFlags !== '无明显异常'
  )
})
const abnormalResultName = computed(() => {
  const abnormal = [...examResults.value, ...labResults.value].find(
    r => r.abnormalFlags && r.abnormalFlags !== '未见明显异常' && r.abnormalFlags !== '无明显异常'
  )
  return abnormal ? `${(abnormal as any).examItem || (abnormal as any).labItemName || (abnormal as any).itemName || '项目'} · 有异常指标` : ''
})
const abnormalResultSummary = computed(() => {
  const abnormal = [...examResults.value, ...labResults.value].find(
    r => r.abnormalFlags && r.abnormalFlags !== '未见明显异常' && r.abnormalFlags !== '无明显异常'
  )
  return abnormal ? abnormal.abnormalFlags : ''
})

function formatDate(iso?: string) {
  if (!iso) return ''
  return iso.slice(0, 10)
}

const healthMetrics = ref([
  { value: '--', label: '待就诊', colorClass: '' },
  { value: '--', label: '就诊记录', colorClass: '' },
  { value: '--', label: '风险等级', colorClass: 'color-success' },
  { value: '0', label: '异常指标', colorClass: '' },
])

const quickLinks = [
  { title: '在线挂号', to: '/registration',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><rect x="3" y="4" width="18" height="18" rx="2"/><path d="M3 10h18"/><path d="M8 2v4M16 2v4"/></svg>' },
  { title: '电子病历', to: '/records/medical',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/><line x1="16" y1="13" x2="8" y2="13"/><line x1="16" y1="17" x2="8" y2="17"/></svg>' },
  { title: '处方记录', to: '/records/prescriptions',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><rect x="3" y="3" width="18" height="18" rx="2"/><path d="M9 12h6M12 9v6"/></svg>' },
  { title: '检查结果', to: '/records/test-results',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><path d="M9 5H7a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2"/><rect x="9" y="3" width="6" height="4" rx="1"/><path d="M9 14l2 2 4-4"/></svg>' },
  { title: '健康趋势', to: '/profile/health-trends',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/></svg>' },
  { title: '健康建议', to: '/profile/lifestyle',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6"><path d="M12 21s-7-4.5-7-11a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 6.5-7 11-7 11z"/><path d="M9 12h6M12 9v6"/></svg>' },
]

onMounted(async () => {
  apptState.value = 'loading'

  // 未登录时跳过 API 调用，避免大量 401 报错
  if (!isLoggedIn.value) {
    apptState.value = 'empty'
    return
  }

  try {
    const summary = await getHomeSummary().catch(() => null)
    const medList = await getMedicalRecordList().catch(() => [])
    const rxList = await getPrescriptionList().catch(() => [])
    const examList = await getExamResultList().catch(() => [])
    const labList = await getLabResultList().catch(() => [])
    homeSummary.value = summary

    // 保存就诊动态数据
    medicalRecords.value = medList
    prescriptions.value = rxList
    examResults.value = examList
    labResults.value = labList

    // 更新健康概览
    const metrics: any[] = []
    metrics.push({ value: summary?.pendingRegistrationCount ?? '--', label: '待就诊', colorClass: '' })
    metrics.push({ value: String(medList.length + rxList.length), label: '诊疗记录', colorClass: '' })
    metrics.push({ value: '--', label: '风险等级', colorClass: 'color-success' })
    metrics.push({ value: String(examList.length + labList.length), label: '检查/检验', colorClass: '' })
    healthMetrics.value = metrics

    // 更新排队状态
    if (summary?.latestRegistration) {
      apptState.value = 'has'
    } else {
      apptState.value = 'empty'
    }
  } catch (e) {
    apptState.value = 'empty'
  }
})
</script>

<style scoped>
/* ═══════════════════════════════════════════════════════════
   HOME — 首页
   ═══════════════════════════════════════════════════════════ */

/* ── Hero 大屏 ── */
.hero {
  position: relative;
  overflow: hidden;
  min-height: 420px;
  display: flex;
  align-items: center;
}

.hero-bg {
  position: absolute;
  inset: 0;
  z-index: 0;
  background:
    radial-gradient(ellipse 80% 50% at 15% 50%, color-mix(in oklch, var(--accent) 6%, transparent) 0%, transparent 65%),
    radial-gradient(ellipse 60% 55% at 85% 40%, color-mix(in oklch, var(--accent) 4%, transparent) 0%, transparent 60%),
    linear-gradient(160deg,
      oklch(95.5% 0.015 155) 0%,
      oklch(97.5% 0.008 160) 40%,
      oklch(97% 0.006 170) 100%
    );
}

.hero-glow {
  position: absolute;
  border-radius: 50%;
  pointer-events: none;
}

.hero-glow--1 {
  top: -25%;
  right: 10%;
  width: 600px;
  height: 600px;
  background: radial-gradient(circle, color-mix(in oklch, var(--accent) 5%, transparent) 0%, transparent 68%);
}

.hero-glow--2 {
  bottom: -20%;
  left: 20%;
  width: 350px;
  height: 350px;
  background: radial-gradient(circle, color-mix(in oklch, var(--accent) 4%, transparent) 0%, transparent 60%);
}

.hero-content {
  position: relative;
  z-index: 1;
  width: 100%;
  display: grid;
  grid-template-columns: 1fr 320px;
  gap: var(--gap-xl);
  align-items: center;
  padding-block: 80px 60px;
}

.hero-eyebrow {
  font-size: var(--fs-sm);
  font-weight: 600;
  letter-spacing: 0.06em;
  color: var(--accent);
}

.hero-eyebrow-row {
  display: flex;
  align-items: center;
  gap: var(--gap-md);
  margin-bottom: var(--gap-md);
}

/* AI 运行中指示器 */
.ai-indicator {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px;
  border-radius: 999px;
  background: color-mix(in oklch, var(--accent) 8%, transparent);
}

.ai-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--success);
  animation: aiPulse 2s ease-in-out infinite;
}

@keyframes aiPulse {
  0%, 100% { opacity: 0.5; transform: scale(0.9); }
  50% { opacity: 1; transform: scale(1.15); }
}

.ai-label {
  font-size: 11px;
  font-weight: 500;
  color: var(--accent);
  letter-spacing: 0.02em;
}

.hero-headline {
  font-size: var(--fs-h1);
  font-weight: 700;
  line-height: 1.15;
  letter-spacing: -0.02em;
  color: var(--fg);
  margin-bottom: var(--gap-lg);
}

.hero-desc {
  font-size: var(--fs-lead);
  line-height: 1.65;
  color: var(--muted);
  max-width: 48ch;
  margin-bottom: var(--gap-xl);
}

.hero-cta {
  display: inline-flex;
  align-items: center;
  padding: 0;
  background: none;
  border: none;
  text-decoration: none;
  cursor: pointer;
  color: var(--accent);
  font-size: 16px;
  font-weight: 600;
  transition: transform 0.2s var(--ease-out);
}

.hero-cta-inner {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 14px 32px;
  background: var(--accent);
  color: white;
  border-radius: var(--radius);
  box-shadow: var(--shadow-sm);
  transition: background 0.2s;
}

.hero-cta-arrow {
  transition: transform 0.25s var(--ease-out);
}

.hero-cta:hover .hero-cta-inner {
  background: oklch(49% 0.13 160);
}

.hero-cta:hover .hero-cta-arrow {
  transform: translateX(4px);
}

.hero-cta:active {
  transform: translateY(1px);
}

.hero-cta:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
  border-radius: var(--radius);
}

/* 排队显示器 */
.queue-display {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: 28px 24px;
  text-align: center;
}

.queue-label {
  font-size: var(--fs-sm);
  font-weight: 600;
  letter-spacing: 0.04em;
  color: var(--muted);
  margin-bottom: var(--gap-sm);
}

.queue-number {
  font-size: 52px;
  font-weight: 700;
  letter-spacing: -0.03em;
  color: var(--accent);
  line-height: 1;
  margin-bottom: var(--gap-md);
}

.queue-stats {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--gap-lg);
}

.queue-stat-value {
  display: block;
  font-family: var(--font-mono);
  font-size: 18px;
  font-weight: 700;
  color: var(--fg);
  font-variant-numeric: tabular-nums;
}

.queue-stat-label {
  display: block;
  font-size: 12px;
  color: var(--muted);
  margin-top: 2px;
}

.queue-dot {
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: var(--border);
  flex-shrink: 0;
}

.queue-detail-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-top: var(--gap-md);
  font-size: 13px;
  color: var(--accent);
  text-decoration: none;
  font-weight: 500;
  transition: opacity 0.15s, gap 0.2s;
}

.queue-detail-link:hover {
  opacity: 0.7;
  gap: 6px;
}

.queue-msg {
  font-size: 13px;
  color: var(--muted);
  margin-top: 10px;
}

.queue-empty,
.queue-loading,
.queue-error {
  padding: 32px 24px;
}

/* Hero 底部过渡弧 */
.hero-arc {
  position: absolute;
  bottom: -1px;
  left: 0;
  right: 0;
  height: 60px;
  z-index: 1;
  line-height: 0;
}

.hero-arc svg {
  width: 100%;
  height: 100%;
}

/* ── 主体区域 ── */
.home-body {
  display: grid;
  grid-template-columns: 1fr 300px;
  gap: var(--gap-xl);
  padding-block: 0 var(--gap-2xl);
  align-items: start;
}

/* ── Section 标题 ── */
.section-heading {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: var(--fs-h3);
  font-weight: 600;
  line-height: 1.4;
  color: var(--fg);
  margin-bottom: var(--gap-lg);
}

.section-heading svg {
  color: var(--muted);
  flex-shrink: 0;
}

.section-heading--compact {
  font-size: 15px;
  margin-bottom: var(--gap-md);
}

/* ── 就诊动态 (timeline 风格) ── */
.activity-section {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: 24px;
}

.activity-feed {
  display: flex;
  flex-direction: column;
}

.activity-item {
  display: flex;
  align-items: center;
  gap: var(--gap-md);
  padding: 14px 12px;
  border-radius: var(--radius);
  cursor: pointer;
  transition: background 0.2s;
  border-bottom: 1px solid var(--border);
}

.activity-item:last-child {
  border-bottom: none;
}

.activity-item:hover {
  background: var(--fg-soft);
}

.activity-item:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}

.activity-icon {
  width: 40px;
  height: 40px;
  border-radius: var(--radius);
  display: grid;
  place-items: center;
  flex-shrink: 0;
  background: var(--fg-soft);
  color: var(--muted);
}

.activity-body {
  flex: 1;
  min-width: 0;
}

.activity-row {
  display: flex;
  align-items: center;
  gap: var(--gap-sm);
  margin-bottom: 4px;
}

.activity-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--fg);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.activity-title--alert {
  color: var(--danger);
}

.activity-item--urgent {
  background: var(--danger-soft);
  margin-top: 4px;
  border-bottom: none;
}

.activity-item--urgent:hover {
  background: color-mix(in oklch, var(--danger) 10%, transparent);
}

.activity-meta {
  font-size: 12px;
  color: var(--muted);
}

.activity-chevron {
  flex-shrink: 0;
  color: var(--border);
  transition: color 0.2s, transform 0.2s;
}

.activity-item:hover .activity-chevron {
  color: var(--muted);
  transform: translateX(2px);
}

.activity-footer {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  width: 100%;
  padding: 12px 0 4px;
  font-size: 13px;
  color: var(--muted);
  text-decoration: none;
  transition: color 0.15s, gap 0.2s;
}

.activity-footer:hover {
  color: var(--fg);
  gap: 6px;
}

.activity-footer svg {
  transition: transform 0.2s;
}

.activity-footer:hover svg {
  transform: translateX(2px);
}

/* ── 右侧栏 ── */
.home-sidebar {
  display: flex;
  flex-direction: column;
  gap: var(--gap-lg);
}

/* 健康概览 — 卡片式 */
.health-section {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: 24px;
}

.health-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--gap-md);
}

/* 健康概览 — 列表布局 */
.health-list {
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 0;
}

.health-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
  border-bottom: 1px solid var(--border);
}

.health-row:last-child {
  border-bottom: none;
}

.health-row-label {
  font-size: 13px;
  color: var(--muted);
}

.health-row-value {
  font-family: var(--font-mono);
  font-size: 15px;
  font-weight: 600;
  color: var(--fg);
  font-variant-numeric: tabular-nums;
}

/* 快捷服务 — 无卡片容器，纯文字布局 */
.quick-section {
  /* 没有 bg/border/radius — 与页面背景融合 */
  padding: 0;
}

.action-dock {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: var(--gap-xs);
}

.action-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 12px 4px;
  border-radius: var(--radius);
  text-decoration: none;
  transition: background 0.2s;
}

.action-item:hover {
  background: var(--fg-soft);
}

.action-item:focus-visible {
  outline: 2px solid var(--accent);
  outline-offset: 2px;
}

.action-icon {
  width: 36px;
  height: 36px;
  border-radius: var(--radius);
  background: var(--fg-soft);
  display: grid;
  place-items: center;
  color: var(--muted);
  transition: background 0.2s, color 0.2s;
}

.action-item:hover .action-icon {
  background: var(--accent-soft);
  color: var(--accent);
}

.action-icon svg {
  width: 18px;
  height: 18px;
}

.action-label {
  font-size: 11px;
  color: var(--muted);
  font-weight: 500;
  text-align: center;
}

/* ── 响应式 ── */
@media (max-width: 960px) {
  .hero-content {
    grid-template-columns: 1fr;
    padding-block: 44px 36px;
    text-align: center;
  }

  .hero-desc {
    margin-inline: auto;
  }

  .hero-right {
    max-width: 320px;
    margin: 0 auto;
  }

  .home-body {
    grid-template-columns: 1fr;
  }

  .home-sidebar {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: var(--gap-lg);
  }

  .action-dock {
    grid-template-columns: repeat(5, 1fr);
  }
}

@media (max-width: 640px) {
  .hero {
    min-height: auto;
  }

  /* 移除装饰光晕 */
  .hero-glow { display: none; }

  .hero-content {
    grid-template-columns: 1fr;
    padding-block: 16px 12px;
    gap: 12px;
    text-align: left;
  }

  /* 移除冗余文案 */
  .hero-eyebrow-row,
  .hero-desc { display: none; }

  .hero-headline {
    font-size: clamp(20px, 5.5vw, 26px);
    margin-bottom: 0;
    line-height: 1.2;
  }

  .hero-cta-inner {
    padding: 10px 20px;
    font-size: 14px;
    gap: 6px;
  }

  .hero-cta-arrow {
    width: 16px;
    height: 16px;
  }

  .hero-arc { display: none; }

  /* 队列 — 内联信息条，无卡片 */
  .hero-right {
    max-width: none;
    margin: 0;
  }

  .queue-display {
    padding: 10px 14px;
    background: var(--fg-soft);
    border: none;
    border-radius: var(--radius);
    display: flex;
    align-items: center;
    gap: var(--gap-sm);
    text-align: left;
  }

  .queue-label { display: none; }

  .queue-number {
    font-size: 20px;
    margin-bottom: 0;
    flex-shrink: 0;
    letter-spacing: -0.02em;
  }

  .queue-stats {
    gap: 6px;
    flex: 1;
    justify-content: flex-start;
  }

  .queue-stat-value {
    font-size: 13px;
  }

  .queue-stat-label {
    font-size: 11px;
  }

  .queue-dot {
    width: 3px;
    height: 3px;
  }

  .queue-detail-link {
    margin-top: 0;
    font-size: 12px;
    flex-shrink: 0;
    white-space: nowrap;
  }

  /* 空/错误态：纯文字一行 */
  .queue-empty,
  .queue-loading,
  .queue-error {
    padding: 10px 14px;
    flex-direction: row;
    justify-content: flex-start;
    gap: var(--gap-sm);
  }

  .queue-empty svg,
  .queue-error svg { display: none; }

  .queue-empty .btn,
  .queue-error .btn { display: none; }

  .queue-msg {
    margin-top: 0;
    font-size: 13px;
  }

  .home-body {
    padding-top: var(--gap-md);
  }

  .home-sidebar {
    grid-template-columns: 1fr;
  }

  .action-dock {
    grid-template-columns: repeat(3, 1fr);
  }

  .action-item {
    padding: 10px 4px;
  }

  .action-icon {
    width: 40px;
    height: 40px;
  }

  .activity-section {
    padding: var(--gap-md);
  }

  .activity-item {
    padding: 10px 8px;
    gap: var(--gap-sm);
  }
}
</style>
