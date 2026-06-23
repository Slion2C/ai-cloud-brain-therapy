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
        <button class="btn btn-secondary btn-sm" @click="retry">重新加载</button>
      </div>

      <template v-else>

        <!-- ═══ 用户头部 — 无边框区块 ═══ -->
        <div class="user-banner" v-animate>
          <div class="user-avatar">{{ (userInfo?.name || '患').slice(0, 1) }}</div>
          <div>
            <h2 class="user-name">{{ userInfo?.name || '患者' }}</h2>
            <p class="user-meta">就诊卡号：<span class="num">{{ userInfo?.username || '--' }}</span></p>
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
                  <strong class="num">↓30%</strong>
                  <span>就诊频率</span>
                </div>
                <div class="trend-item">
                  <strong>2</strong>
                  <span>本月就诊</span>
                </div>
                <div class="trend-item good">
                  <strong>低</strong>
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
import { ref, computed, onMounted } from 'vue'
import { useAuth } from '@/composables/useAuth'
import { useRecords } from '@/composables/useRecords'
const { fetchPatientInfo, currentUser } = useAuth()
const { getRegistrationList, getMedicalRecordList, getPrescriptionList } = useRecords()

const loading = ref(true)
const error = ref(false)
const userInfo = ref<any>(null)

interface VisitItem { id: number; month: string; day: string; dept: string; doctor: string; status: string }
const recentVisits = ref<VisitItem[]>([])
const recentMedicalRecords = ref<any[]>([])
const recentPrescriptions = ref<any[]>([])

const basicInfo = computed(() => [
  { label: '性别', value: userInfo.value?.gender || '--' },
  { label: '年龄', value: userInfo.value?.age ? `${userInfo.value.age} 岁` : '--' },
  { label: '联系电话', value: userInfo.value?.phone || '--' },
  { label: '过敏史', value: userInfo.value?.allergyHistory || '无' },
])

const historyTags = computed(() => {
  const tags: { name: string; neutral?: boolean }[] = []
  if (userInfo.value?.pastHistory && userInfo.value.pastHistory !== '无重大既往史') {
    tags.push({ name: userInfo.value.pastHistory })
  } else {
    tags.push({ name: '无重大既往史', neutral: true })
  }
  if (userInfo.value?.currentMedication && userInfo.value.currentMedication !== '无') {
    // currentMedication 作为一条用药备注展示
  }
  return tags
})

const currentMeds = computed(() => {
  const meds: { name: string; detail: string; type: string }[] = []
  if (userInfo.value?.currentMedication && userInfo.value.currentMedication !== '无') {
    meds.push({ name: userInfo.value.currentMedication, detail: '当前用药', type: '服用中' })
  }
  return meds
})

function formatMonthDay(value: string) {
  if (!value) return { month: '--', day: '--' }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return { month: '--', day: '--' }
  return {
    month: String(date.getMonth() + 1).padStart(2, '0'),
    day: String(date.getDate()).padStart(2, '0')
  }
}

function mapVisit(item: any) {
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

function mapMedicalRecord(item: any) {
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

function mapPrescription(item: any) {
  const { month, day } = formatMonthDay(item.createdAt)
  const drugNames = Array.isArray(item.items) && item.items.length
    ? item.items.map((drug: any) => drug.drugName).filter(Boolean).join(' · ')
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
  const [visits, records, prescriptions] = await Promise.all([
    getRegistrationList(),
    getMedicalRecordList(),
    getPrescriptionList()
  ])
  recentVisits.value = visits.slice(0, 3).map(mapVisit)
  recentMedicalRecords.value = records.slice(0, 2).map(mapMedicalRecord)
  recentPrescriptions.value = prescriptions.slice(0, 2).map(mapPrescription)
}

async function retry() {
  loading.value = true
  error.value = false
  try {
    await Promise.all([
      fetchPatientInfo().then(info => { userInfo.value = info }),
      loadVisitFeed(),
    ])
    loading.value = false
  } catch (e) {
    loading.value = false
    error.value = true
  }
}

onMounted(async () => {
  try {
    await Promise.all([
      fetchPatientInfo().then(info => { userInfo.value = info }),
      loadVisitFeed(),
    ])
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
  .user-banner { flex-direction: column; text-align: center; }
  .info-grid { grid-template-columns: 1fr 1fr; }
  .feed-row { flex-wrap: wrap; gap: 4px; }
  .feed-secondary { width: 100%; }
  .med-chip { flex-direction: column; text-align: center; gap: 2px; }
  .trend-row { flex-direction: column; }
}
</style>
