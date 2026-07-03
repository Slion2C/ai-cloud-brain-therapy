<template>
  <section class="section">
    <div class="container">

      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <a href="/">首页</a>
          <span class="sep">/</span>
          <span class="current">个人中心</span>
        </nav>
      </div>

      <!-- Loading -->
      <div v-if="loading" class="loading-shell" v-animate>
        <div class="sk-row"><div class="sk-avatar"></div><div class="sk-line w-40"></div></div>
        <div class="sk-line w-60"></div>
        <div class="sk-box h-80"></div>
      </div>

      <!-- Error -->
      <div v-else-if="error" class="state-error" v-animate>
        <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <p>加载个人信息失败</p>
        <button type="primary" size="small" @click="retry">重新加载</button>
      </div>

      <template v-else>

        <!-- ═══ 用户头部 — 无边框区块 ═══ -->
        <div class="user-banner" v-animate>
          <div class="user-avatar">{{ patientInfo?.name?.[0] || '患' }}</div>
          <div>
            <h2 class="user-name">{{ patientInfo?.name || '患者' }}</h2>
            <p class="user-meta">账号：<span class="num">{{ patientInfo?.username || '—' }}</span></p>
          </div>
        </div>

        <!-- ═══ Grid 容器：PC 两列，手机调整顺序 ═══ -->
        <div class="profile-grid" v-animate>

          <div class="area-basic">
            <div class="info-section">
              <div>
                <h3 class="sec-label">基本信息</h3>
                <div class="info-grid">
                  <div v-for="item in basicInfo" :key="item.label" class="info-cell">
                    <span class="info-label">{{ item.label }}</span>
                    <span class="info-value">{{ item.value }}</span>
                  </div>
                </div>
              </div>
              <div class="info-divider"></div>
              <div>
                <h3 class="sec-label">既往病史</h3>
                <div class="tag-row">
                  <span v-for="tag in historyTags" :key="tag.name" class="tag" :class="{ 'tag-neutral': tag.neutral }">{{ tag.name }}</span>
                </div>
              </div>
            </div>
          </div>

          <div class="area-trends">
            <div class="trend-block">
              <div class="trend-head">
                <h3 class="sec-label" style="color:var(--accent);">健康变化趋势</h3>
                <div class="trend-links">
                  <router-link to="/profile/lifestyle" class="link-more">生活建议</router-link>
                  <router-link to="/profile/health-trends" class="link-more">详情</router-link>
                </div>
              </div>
              <p class="trend-summary">近 3 个月关键指标趋于稳定，建议继续当前治疗方案。</p>
              <div class="trend-row">
                <div class="trend-item">
                  <strong class="num">{{ visitTrendText }}</strong>
                  <span>就诊频率</span>
                </div>
                <div class="trend-item">
                  <strong>{{ monthlyVisits }}</strong>
                  <span>本月就诊</span>
                </div>
                <div class="trend-item" :class="riskLevelClass">
                  <strong>{{ riskLevelText }}</strong>
                  <span>风险等级</span>
                </div>
              </div>
            </div>
          </div>

          <div class="area-feed">
            <div class="block-surface">
              <div class="block-head">
                <h3 class="sec-label">就诊动态</h3>
                <router-link to="/records" class="link-more">全部记录</router-link>
              </div>
              <div class="feed-list">
                <h4 class="feed-cat">挂号</h4>
                <div v-for="v in recentVisits" :key="v.id" class="feed-row" @click="$router.push(`/registration/detail?registrationId=${v.id}`)">
                  <span class="feed-date">{{ v.month }}/{{ v.day }}</span>
                  <span class="feed-primary">{{ v.dept }} · {{ v.doctor }}</span>
                  <span class="badge" :class="v.status === '待就诊' || v.status === '就诊中' ? 'badge-accent' : 'badge-success'">{{ v.status }}</span>
                </div>
                <div v-if="!recentVisits.length" class="feed-row">
                  <span class="feed-primary">暂无挂号记录</span>
                </div>
              </div>
              <div class="feed-list">
                <h4 class="feed-cat">病历</h4>
                <div v-for="record in recentMedicalRecords" :key="record.id" class="feed-row" @click="$router.push('/records/medical')">
                  <span class="feed-date">{{ record.month }}/{{ record.day }}</span>
                  <span class="feed-primary">{{ record.dept }}</span>
                  <span class="feed-secondary">{{ record.summary }}</span>
                  <span class="badge" :class="record.confirmed ? 'badge-success' : 'badge-accent'">{{ record.confirmed ? '已确认' : '待确认' }}</span>
                </div>
                <div v-if="!recentMedicalRecords.length" class="feed-row">
                  <span class="feed-primary">暂无病历记录</span>
                </div>
              </div>
              <div class="feed-list">
                <h4 class="feed-cat">处方</h4>
                <div v-for="prescription in recentPrescriptions" :key="prescription.id" class="feed-row" @click="$router.push('/records/prescriptions')">
                  <span class="feed-date">{{ prescription.month }}/{{ prescription.day }}</span>
                  <span class="feed-primary">处方 #{{ prescription.no }}</span>
                  <span class="feed-secondary">{{ prescription.summary }}</span>
                  <span class="badge" :class="prescription.status === '待取药' ? 'badge-accent' : 'badge-success'">{{ prescription.status }}</span>
                </div>
                <div v-if="!recentPrescriptions.length" class="feed-row">
                  <span class="feed-primary">暂无处方记录</span>
                </div>
              </div>
            </div>
          </div>

          <div class="area-meds">
            <div class="meds-section">
              <h3 class="sec-label">当前用药</h3>
              <div class="meds-row">
                <div v-for="med in currentMeds" :key="med.name" class="med-chip">
                  <span class="med-chip-name">{{ med.name }}</span>
                  <span class="med-chip-detail">{{ med.detail }}</span>
                  <span class="badge" :class="med.type === '服用中' ? 'badge-warn' : 'badge-accent'">{{ med.type }}</span>
                </div>
              </div>
            </div>
          </div>

        </div>

        </template>

    </div>
  </section>
</template>

<script setup lang="ts">
// @ts-nocheck
import { ref, computed, onMounted } from 'vue'
import { useAuth } from '@/composables/useAuth'
import { useHealth } from '@/composables/useHealth'
import { useRecords } from '@/composables/useRecords'
import { useRegistration } from '@/composables/useRegistration'
import type { PatientInfo, HealthTrendItem } from '@/types'
const { getPatientInfo } = useAuth()
const { getHealthTrend } = useHealth()
const { getMedicalRecordList, getPrescriptionList } = useRecords()
const { getRegistrationList } = useRegistration()

const loading = ref(true)
const error = ref(false)
const patientInfo = ref<PatientInfo | null>(null)
const recentVisits = ref<any[]>([])
const recentMedicalRecords = ref<any[]>([])
const recentPrescriptions = ref<any[]>([])
const trendData = ref<HealthTrendItem[]>([])

const basicInfo = ref([
  { label: '性别', value: '—' },
  { label: '年龄', value: '—' },
  { label: '联系电话', value: '—' },
  { label: '过敏史', value: '—' },
  { label: '既往史', value: '—' },
])

// 既往病史从患者信息的 pastHistory 字段解析
const historyTags = computed(() => {
  const raw = patientInfo.value?.pastHistory
  if (!raw || !raw.trim()) return [{ name: '—', neutral: true }]
  return raw.split(/[,，;；]/).filter(Boolean).map((item) => {
    const trimmed = item.trim()
    return { name: trimmed, neutral: trimmed.startsWith('无') || trimmed.startsWith('否认') }
  })
})

// 健康趋势统计
const thisMonth = computed(() => new Date().getMonth() + 1)
const thisYear = computed(() => new Date().getFullYear())
const thisMonthData = computed(() =>
  trendData.value.filter(d => {
    const m = d.date.slice(5, 7)
    return m === String(thisMonth.value).padStart(2, '0')
  })
)
const lastMonthData = computed(() => {
  const lm = thisMonth.value === 1 ? 12 : thisMonth.value - 1
  const ly = thisMonth.value === 1 ? thisYear.value - 1 : thisYear.value
  return trendData.value.filter(d => {
    const parts = d.date.split('-')
    return Number(parts[0]) === ly && Number(parts[1]) === lm
  })
})
const monthlyVisits = computed(() => {
  const days = new Set(thisMonthData.value.map(d => d.date))
  return days.size
})
const lastMonthlyVisits = computed(() => {
  const days = new Set(lastMonthData.value.map(d => d.date))
  return days.size
})
const visitTrendText = computed(() => {
  if (lastMonthlyVisits.value === 0) return '—'
  const change = ((monthlyVisits.value - lastMonthlyVisits.value) / lastMonthlyVisits.value * 100).toFixed(0)
  const symbol = monthlyVisits.value >= lastMonthlyVisits.value ? '↑' : '↓'
  return `${symbol}${Math.abs(Number(change))}%`
})
const riskLevelText = computed(() => {
  const abnormal = trendData.value.filter(d => d.status === 'ABNORMAL').length
  if (abnormal > 10) return '高'
  if (abnormal > 3) return '中'
  return '低'
})
const riskLevelClass = computed(() => {
  if (riskLevelText.value === '高') return 'bad'
  if (riskLevelText.value === '中') return ''
  return 'good'
})

// 当前用药取最近处方中的药品
const currentMeds = computed(() => {
  const latest = recentPrescriptions.value?.[0]
  if (!latest?.items?.length) return [{ name: '暂无', detail: '', type: '未开具' }]
  return latest.items.map((item: any) => {
    const detail = [item.specification, item.dosage, item.frequency, item.usageMethod].filter(Boolean).join(' · ')
    return { name: item.drugName, detail, type: '服用中' }
  })
})

function formatMonthDay(value) {
  if (!value) return { month: '--', day: '--' }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return { month: '--', day: '--' }
  return {
    month: String(date.getMonth() + 1).padStart(2, '0'),
    day: String(date.getDate()).padStart(2, '0')
  }
}

function mapVisit(item) {
  const { month, day } = formatMonthDay(item.visitDate)
  return {
    id: item.registrationId,
    dept: item.departmentName || '未知科室',
    doctor: [item.doctorName, item.doctorTitle].filter(Boolean).join(' ') || '未分配医生',
    month,
    day,
    status: item.statusLabel || item.status || '未知'
  }
}

function mapMedicalRecord(item) {
  const { month, day } = formatMonthDay(item.visitTime || item.createdAt)
  return {
    id: item.recordId,
    dept: item.departmentName || '未知科室',
    summary: item.chiefComplaint || item.diagnosis || '病历记录',
    month,
    day,
    confirmed: Boolean(item.doctorConfirmed)
  }
}

function mapPrescription(item) {
  const { month, day } = formatMonthDay(item.createdAt)
  const drugNames = Array.isArray(item.items) && item.items.length
    ? item.items.map(drug => drug.drugName).filter(Boolean).join(' · ')
    : item.diagnosis || '处方记录'
  return {
    id: item.prescriptionId,
    no: item.prescriptionNo,
    summary: drugNames,
    month,
    day,
    status: item.statusLabel || '已开具'
  }
}

async function loadVisitFeed() {
  const [info, visits, records, prescriptions, trends] = await Promise.all([
    getPatientInfo().catch(() => null),
    getRegistrationList().catch(() => []),
    getMedicalRecordList().catch(() => []),
    getPrescriptionList().catch(() => []),
    getHealthTrend().catch(() => []),
  ])
  trendData.value = trends || []
  if (info) {
    patientInfo.value = info
    basicInfo.value = [
      { label: '性别', value: info.gender || '—' },
      { label: '年龄', value: info.age ? `${info.age} 岁` : '—' },
      { label: '联系电话', value: info.phone || '—' },
      { label: '过敏史', value: info.allergyHistory || '—' },
      { label: '既往史', value: info.pastHistory || '—' },
    ]
  }
  recentVisits.value = visits.slice(0, 3).map(mapVisit)
  recentMedicalRecords.value = records.slice(0, 2).map(mapMedicalRecord)
  recentPrescriptions.value = prescriptions.slice(0, 2).map(mapPrescription)
}

async function retry() {
  loading.value = true
  error.value = false
  try {
    await loadVisitFeed()
    loading.value = false
  } catch (e) {
    loading.value = false
    error.value = true
  }
}

onMounted(async () => {
  try {
    await loadVisitFeed()
    loading.value = false
  } catch (e) {
    loading.value = false
    error.value = true
  }
})
</script>

<style scoped>
/* ═══ Shared ═══ */
.sec-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--muted);
  letter-spacing: 0.03em;
  margin-bottom: var(--gap-md);
}
.link-more {
  font-size: 13px;
  color: var(--accent);
  font-weight: 500;
  transition: color 0.15s;
}
.link-more:hover { color: var(--fg); }
.trend-links { display: flex; align-items: center; gap: var(--gap-sm); }

/* ═══ User banner — 无边框 ═══ */
.user-banner {
  display: flex;
  align-items: center;
  gap: var(--gap-lg);
  padding: var(--gap-lg) 0;
  margin-bottom: var(--gap-md);
}
.user-avatar {
  width: 64px; height: 64px;
  border-radius: 50%;
  background: var(--accent-bg);
  color: var(--accent);
  display: grid;
  place-items: center;
  font-size: 24px;
  font-weight: 700;
  flex-shrink: 0;
}
.user-name {
  font-size: 22px;
  font-weight: 700;
  margin-bottom: 4px;
}
.user-meta {
  font-size: 13px;
  color: var(--muted);
}

/* ═══ Info section — 仅间距 ═══ */
.info-section {
  margin-bottom: var(--gap-lg);
}
.info-divider {
  height: 1px;
  background: var(--border);
  margin: var(--gap-md) 0;
}
.info-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: var(--gap-sm) var(--gap-lg);
}
.info-cell { padding: 4px 0; }
.info-label { display: block; font-size: 12px; color: var(--muted); margin-bottom: 2px; }
.info-value { font-size: 14px; font-weight: 500; color: var(--fg); }

.tag-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.tag {
  display: inline-flex;
  padding: 4px 14px;
  background: var(--accent-soft);
  color: var(--accent);
  border-radius: 999px;
  font-size: 12px;
}
.tag-neutral { background: var(--fg-soft); color: var(--muted); }

/* ═══ Block surface — 就诊动态 ═══ */
.block-surface {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: var(--gap-lg);
  margin-bottom: var(--gap-lg);
}
.block-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--gap-md);
}
.block-head .sec-label { margin-bottom: 0; }

.feed-list { margin-bottom: var(--gap-md); }
.feed-list:last-child { margin-bottom: 0; }
.feed-cat {
  font-size: 11px;
  font-weight: 600;
  color: var(--muted);
  letter-spacing: 0.06em;
  margin-bottom: 4px;
  padding-left: 2px;
}
.feed-row {
  display: flex;
  align-items: center;
  gap: var(--gap-md);
  padding: 10px 8px;
  border-radius: var(--radius);
  cursor: default;
  transition: background 0.12s;
}
.feed-row:hover { background: var(--fg-soft); }
.feed-date {
  font-size: 12px;
  color: var(--muted);
  white-space: nowrap;
  font-feature-settings: "tnum";
  min-width: 36px;
}
.feed-primary {
  font-size: 14px;
  font-weight: 500;
  color: var(--fg);
  white-space: nowrap;
}
.feed-secondary {
  flex: 1;
  font-size: 13px;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ═══ Meds — 无边框 ═══ */
.meds-section {
  margin-bottom: var(--gap-lg);
}
.meds-row {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.med-chip {
  display: flex;
  align-items: center;
  gap: var(--gap-sm);
  padding: 10px 14px;
  background: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius);
}
.med-chip-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--fg);
  white-space: nowrap;
}
.med-chip-detail {
  flex: 1;
  font-size: 13px;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ═══ Profile grid — PC 两列，手机按优先级重排 ═══ */
.profile-grid {
  display: grid;
  gap: var(--gap-lg);
  margin-bottom: var(--gap-lg);
  align-items: start;
}
.profile-grid .info-section,
.profile-grid .trend-block,
.profile-grid .block-surface,
.profile-grid .meds-section {
  margin-bottom: 0;
}

/* Desktop: 两列，就诊动态跨列 */
@media (min-width: 961px) {
  .profile-grid {
    grid-template-columns: 1fr 1fr;
    grid-template-areas:
      "basic trends"
      "feed  feed"
      "meds  meds";
  }
  .area-basic  { grid-area: basic; }
  .area-trends { grid-area: trends; }
  .area-feed   { grid-area: feed; }
  .area-meds   { grid-area: meds; }
}

/* Mobile: 单列，就诊动态优先于健康趋势 */
@media (max-width: 960px) {
  .profile-grid {
    grid-template-columns: 1fr;
    grid-template-areas:
      "basic"
      "feed"
      "trends"
      "meds";
  }
  .area-basic  { grid-area: basic; }
  .area-feed   { grid-area: feed; }
  .area-trends { grid-area: trends; }
  .area-meds   { grid-area: meds; }
}

/* ═══ Trend block — accent bg ═══ */
.trend-block {
  background: linear-gradient(135deg, var(--accent-light), var(--accent-bg));
  border: 1px solid var(--accent-soft);
  border-radius: var(--radius-lg);
  padding: var(--gap-lg);
}
.trend-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--gap-sm);
}
.trend-head .sec-label { margin-bottom: 0; }
.trend-summary {
  font-size: 14px;
  color: var(--muted);
  margin-bottom: var(--gap-md);
  line-height: 1.5;
}
.trend-row {
  display: flex;
  gap: var(--gap-md);
}
.trend-item {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 14px;
  background: rgba(255,255,255,0.6);
  backdrop-filter: blur(4px);
  border-radius: var(--radius);
  font-size: 12px;
  color: var(--muted);
}
.trend-item strong {
  font-size: 22px;
  font-weight: 700;
  color: var(--fg);
}
.trend-item.good strong { color: var(--success); }

/* ═══ States ═══ */
.state-error {
  text-align: center;
  padding: 60px var(--gap-lg);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--gap-md);
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
}
.state-error p { color: var(--muted); font-size: 14px; }

/* ═══ Loading skeleton ═══ */
.loading-shell { display: flex; flex-direction: column; gap: var(--gap-lg); }
.sk-row { display: flex; align-items: center; gap: var(--gap-lg); }
.sk-avatar {
  width: 64px; height: 64px; border-radius: 50%;
  background: linear-gradient(90deg,var(--fg-soft) 25%,var(--border) 50%,var(--fg-soft) 75%);
  background-size: 200% 100%; animation: shimmer 1.4s ease-in-out infinite;
}
.sk-line {
  height: 14px; border-radius: 6px;
  background: linear-gradient(90deg,var(--fg-soft) 25%,var(--border) 50%,var(--fg-soft) 75%);
  background-size: 200% 100%; animation: shimmer 1.4s ease-in-out infinite;
}
.sk-box {
  height: 80px; border-radius: var(--radius-lg);
  background: linear-gradient(90deg,var(--fg-soft) 25%,var(--border) 50%,var(--fg-soft) 75%);
  background-size: 200% 100%; animation: shimmer 1.4s ease-in-out infinite;
}
.w-40 { width: 40%; } .w-60 { width: 60%; }
@keyframes shimmer {
  0% { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}

/* ═══ Responsive ═══ */
@media (max-width: 960px) {
  .profile-split { grid-template-columns: 1fr; }
}

@media (max-width: 640px) {
  .profile-grid {
    gap: var(--gap-sm);
    width: 100%;
    min-width: 0;
    overflow: hidden;
    word-break: break-word;
    overflow-wrap: break-word;
  }
  .profile-grid * { max-width: 100%; }

  .user-banner {
    flex-direction: column;
    text-align: center;
    padding: var(--gap-sm) 0;
    gap: var(--gap-md);
  }
  .user-avatar { width: 48px; height: 48px; font-size: 18px; }
  .user-name { font-size: 18px; }
  .info-grid { grid-template-columns: 1fr 1fr; gap: 4px var(--gap-md); }
  .info-section { margin-bottom: 0; }

  /* 就诊动态卡片 */
  .block-surface {
    padding: var(--gap-sm);
    width: 100%;
    min-width: 0;
    max-width: 100%;
    box-sizing: border-box;
    overflow: hidden;
  }
  .feed-list { margin-bottom: var(--gap-sm); }
  .feed-row {
    flex-wrap: nowrap;
    gap: 3px;
    padding: 5px 2px;
    width: 100%;
    min-width: 0;
    max-width: 100%;
    box-sizing: border-box;
    overflow: hidden;
  }
  .feed-row > * { min-width: 0; max-width: 100%; }
  .feed-row .badge {
    flex-shrink: 0;
    font-size: 9px;
    padding: 1px 4px;
    white-space: nowrap;
    max-width: 40%;
  }
  .feed-date { font-size: 10px; min-width: 22px; flex-shrink: 0; }
  .feed-primary {
    font-size: 11px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    flex-shrink: 1;
    min-width: 0;
    max-width: 100%;
  }
  .feed-secondary {
    width: 100%;
    max-width: 100%;
    font-size: 11px;
    order: 10;
    margin-top: 2px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  /* 健康趋势卡片 */
  .trend-block {
    padding: var(--gap-sm);
    width: 100%;
    min-width: 0;
    max-width: 100%;
    box-sizing: border-box;
    overflow: hidden;
  }
  .trend-head { gap: 4px; }
  .trend-links { gap: 4px; flex-shrink: 0; }
  .trend-links .link-more { font-size: 11px; white-space: nowrap; }
  .trend-summary { font-size: 12px; margin-bottom: var(--gap-sm); overflow: hidden; text-overflow: ellipsis; }
  .trend-row {
    flex-direction: row;
    gap: 3px;
    width: 100%;
    min-width: 0;
    max-width: 100%;
  }
  .trend-item {
    padding: 4px 2px;
    min-width: 0;
    width: 0;
    flex: 1;
    max-width: 100%;
    box-sizing: border-box;
    overflow: hidden;
  }
  .trend-item strong { font-size: 14px; max-width: 100%; overflow: hidden; text-overflow: ellipsis; }
  .trend-item span { font-size: 10px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 100%; }

  /* 当前用药卡片 */
  .meds-section { margin-bottom: 0; }
  .meds-row { gap: 3px; }
  .med-chip {
    flex-direction: row;
    flex-wrap: nowrap;
    gap: 3px;
    padding: 5px 6px;
    align-items: center;
    width: 100%;
    min-width: 0;
    max-width: 100%;
    box-sizing: border-box;
    overflow: hidden;
  }
  .med-chip-name { font-size: 12px; flex-shrink: 0; max-width: 40%; overflow: hidden; text-overflow: ellipsis; }
  .med-chip-detail {
    font-size: 10px;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    min-width: 0;
    flex: 1;
    max-width: 100%;
  }
  .med-chip .badge {
    font-size: 9px;
    padding: 1px 4px;
    flex-shrink: 0;
    max-width: 30%;
  }

  .tag-row { gap: 3px; }
  .tag { font-size: 10px; padding: 2px 6px; max-width: 100%; overflow: hidden; text-overflow: ellipsis; }
}

@media (max-width: 400px) {
  .info-grid { grid-template-columns: 1fr; }
  .feed-row { padding: 4px 1px; gap: 2px; }
  .feed-row .badge { font-size: 8px; padding: 1px 3px; }
  .feed-date { min-width: 18px; font-size: 9px; }
  .feed-primary { font-size: 10px; }
  .trend-item strong { font-size: 12px; }
  .trend-item span { font-size: 9px; }
  .med-chip { padding: 3px 4px; }
  .med-chip-name { font-size: 11px; }
  .med-chip-detail { font-size: 9px; }
}
</style>
