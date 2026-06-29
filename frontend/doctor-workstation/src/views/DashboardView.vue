<template>
  <div>
    <!-- Stat cards -->
    <div class="stat-grid" role="group" aria-label="今日概览">
      <div v-for="(stat, i) in filteredStats" :key="i" class="stat-card fade-in" :style="{ animationDelay: i * 0.06 + 's' }">
        <div class="stat-icon" :class="stat.color" aria-hidden="true" v-html="stat.icon"></div>
        <div class="stat-number" role="status">{{ stat.value }}</div>
        <div class="stat-label">{{ stat.label }}</div>
        <div v-if="stat.progress" class="stat-progress" role="progressbar" :aria-valuenow="stat.progress" aria-valuemin="0" aria-valuemax="100">
          <div class="stat-progress-fill" :class="stat.color" :style="{ width: stat.progress + '%' }"></div>
        </div>
        <div class="stat-trend" :class="stat.trendClass || ''" v-else>{{ stat.trend }}</div>
      </div>
    </div>

    <div class="grid-2-1">
      <!-- Left Column -->
      <div class="left-col-stack">
        <!-- Recent patients -->
        <div class="section-card">
          <div class="section-title">最近患者</div>
          <div class="section-body card-list-body">
            <div v-for="(p, i) in recentPatients" :key="i" class="list-row" :class="{ 'no-border': i === recentPatients.length - 1 }">
              <div class="list-row-avatar">{{ p.name[0] }}</div>
              <div class="list-row-info">
                <div class="list-row-title">
                  {{ p.name }}
                  <span v-if="p.badge" :class="['badge', p.badgeClass]">{{ p.badge }}</span>
                </div>
                <div class="list-row-detail">{{ p.detail }}</div>
              </div>
              <router-link :to="p.to" class="btn btn-sm btn-secondary" :aria-label="'查看 ' + p.name + ' 详情'">查看</router-link>
            </div>
          </div>
          <div class="card-footer">
            <router-link to="/patient-list" class="btn btn-ghost btn-sm">查看全部患者 →</router-link>
          </div>
        </div>

        <!-- Pending RX -->
        <div class="section-card">
          <div class="section-title">待处理处方审核</div>
          <div class="section-body">
            <div v-for="(rx, i) in pendingRx" :key="i" class="rx-item">
              <div class="rx-item-info">
                <div class="rx-item-name">{{ rx.drug }}</div>
                <div class="rx-item-meta">患者: {{ rx.patient }} · {{ rx.duration }}</div>
              </div>
              <span class="badge" :class="rx.badgeClass">{{ rx.badge }}</span>
            </div>
          </div>
        </div>
      </div>

      <!-- Right Column -->
      <div class="right-col-stack">
        <div class="section-card">
          <div class="section-title">系统通知</div>
          <div class="section-body card-list-body">
            <div v-for="(n, i) in notices" :key="i" class="notice-row" :class="{ 'no-border': i === notices.length - 1 }">
              <span class="notice-dot" :class="n.unread ? 'unread' : 'read'" aria-hidden="true"></span>
              <div class="notice-content">
                <div class="notice-text">{{ n.title }}</div>
                <div class="notice-time">{{ n.time }}</div>
              </div>
            </div>
          </div>
        </div>
        <div class="section-card">
          <div class="section-title">快捷操作</div>
          <div class="section-body quick-actions">
            <router-link to="/patient-list" class="btn btn-secondary action-btn">查看待诊患者列表</router-link>
            <router-link to="/consultation-record" class="btn btn-secondary action-btn">新建问诊记录</router-link>
            <router-link to="/medical-history" class="btn btn-secondary action-btn">查阅历史病历</router-link>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRole } from '@/composables/useRole'
import { useDoctorAuth } from '@/composables/useDoctorAuth'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'
import { fetchNotifications } from '@/api/client'
import type { WorkbenchResponse, NotificationListResponse } from '@/types'

const { currentRole, isRole } = useRole()
const { fetchDoctorTodayStatistics } = useDoctorAuth()
const { fetchDoctorWorkbench } = useDoctorConsultation()

const loading = ref(true)
const workbenchData = ref<WorkbenchResponse | null>(null)
const todayStats = ref<any>(null)
const notifications = ref<NotificationListResponse | null>(null)

// Role-filtered stats
const filteredStats = computed(() => {
  if (isRole('lab')) {
    return [
      { value: String(todayStats.value?.pendingCount ?? 0), label: '待处理检验申请', trend: '', color: 'accent',
        icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="3" y="2" width="14" height="16" rx="2"/><path d="M7 7h6"/><path d="M7 11h6"/><path d="M7 15h3"/></svg>' },
    ]
  }
  if (isRole('exam')) {
    return [
      { value: String(todayStats.value?.pendingCount ?? 0), label: '待处理检查申请', trend: '', color: 'accent',
        icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="3" y="2" width="14" height="16" rx="2"/><path d="M7 7h6"/><path d="M7 11h6"/><path d="M7 15h3"/></svg>' },
    ]
  }
  if (isRole('pharmacy')) {
    return [
      { value: String(todayStats.value?.pendingCount ?? 0), label: '待发药处方', trend: '', color: 'warning',
        icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="5" y="2" width="10" height="16" rx="2"/><path d="M5 8h10"/></svg>' },
    ]
  }
  // doctor role
  const s = (workbenchData.value?.stats || workbenchData.value?.statistics) as any
  return [
    { value: String(s?.pendingCount ?? 0), label: '今日待诊人数', trend: s?.pendingCount ? `待诊 ${s.pendingCount} 人` : '', trendClass: s?.pendingCount ? 'up' : '', color: 'accent',
      icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="3" y="2" width="14" height="16" rx="2"/><path d="M7 7h6"/><path d="M7 11h6"/><path d="M7 15h3"/></svg>' },
    { value: String(s?.completedCount ?? 0), label: '已完成就诊', trend: '', color: 'success', progress: s?.completedCount ? 70 : 0,
      icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><path d="M4 10l4 4 8-8"/></svg>' },
    { value: String(s?.highRiskCount ?? 0), label: '高风险提醒', trend: s?.highRiskCount ? '需立即关注' : '', trendClass: s?.highRiskCount ? 'down' : '', color: 'danger',
      icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><path d="M10 2L2 18h16L10 2z"/><path d="M10 8v4"/><path d="M10 14v.5"/></svg>' },
    { value: String(s?.pendingPrescriptionReviewCount ?? 0), label: '待处理处方审核', trend: s?.pendingPrescriptionReviewCount ? '等待 AI 审核' : '', color: 'warning',
      icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="5" y="2" width="10" height="16" rx="2"/><path d="M5 8h10"/></svg>' },
  ]
})

const recentPatients = computed(() => {
  const raw = workbenchData.value?.recentPatients
  if (!raw || !Array.isArray(raw)) return []
  return raw.map((p: any) => {
    // 兼容 mock 格式（patientName）和后端真实格式（title）
    const name = p.patientName || p.title || '未知患者'
    const gender = p.gender || ''
    const age = p.age ?? ''
    const complaint = p.chiefComplaint || ''
    const riskLevel = p.riskLevel || p.level || ''
    const regId = p.registrationId || (p.targetPath ? p.targetPath.match(/registrationId=(\d+)/)?.[1] : null)
    const detail = p.description || (gender && age ? `${gender} · ${age}岁 · ${complaint}` : complaint) || ''
    return {
      name,
      badge: riskLevel === '高风险' ? '高风险' : riskLevel === '中风险' ? '中风险' : '',
      badgeClass: riskLevel === '高风险' ? 'badge-danger' : riskLevel === '中风险' ? 'badge-warning' : '',
      detail,
      to: `/patient-detail?registrationId=${regId || ''}`,
    }
  })
})

const pendingRx = computed(() => {
  const count = workbenchData.value?.stats?.pendingPrescriptionReviewCount ?? 0
  if (count === 0) return []
  return [
    { drug: '待审核处方', patient: `${count} 张处方待处理`, duration: '', badge: '待审核', badgeClass: 'badge-warning' },
  ]
})

const notices = computed(() => {
  if (!notifications.value?.items) return []
  return notifications.value.items.slice(0, 5).map((n: any) => ({
    title: `${n.title}: ${n.content}`,
    time: n.createdAt ? formatTimeAgo(n.createdAt) : '',
    unread: !n.read,
  }))
})

function formatTimeAgo(iso: string): string {
  const diff = Date.now() - new Date(iso).getTime()
  const minutes = Math.floor(diff / 60000)
  if (minutes < 1) return '刚刚'
  if (minutes < 60) return `${minutes} 分钟前`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours} 小时前`
  return `${Math.floor(hours / 24)} 天前`
}

onMounted(async () => {
  try {
    const roleId = currentRole.value as string
    workbenchData.value = await fetchDoctorWorkbench(roleId)
  } catch { /* workbench 失败不影响页面 */ }
  try {
    todayStats.value = await fetchDoctorTodayStatistics()
  } catch { /* 统计失败不影响页面 */ }
  try {
    notifications.value = await fetchNotifications()
  } catch { /* 通知失败不影响页面 */ }
  loading.value = false
})
</script>

<style scoped>
.left-col-stack, .right-col-stack { display: flex; flex-direction: column; gap: 20px; }

/* Stat progress bar */
.stat-progress { height: 4px; background: var(--border); border-radius: 2px; overflow: hidden; margin-top: 2px; }
.stat-progress-fill { height: 100%; border-radius: 2px; transition: width 0.6s ease; }
.stat-progress-fill.accent { background: var(--accent); }
.stat-progress-fill.success { background: var(--success); }
.stat-progress-fill.warning { background: var(--warning); }
.stat-progress-fill.danger { background: var(--danger); }

/* List row pattern */
.card-list-body { padding: 0 20px; }
.list-row { display: flex; align-items: center; gap: 12px; padding: 10px 0; border-bottom: 1px solid var(--border); }
.list-row.no-border { border-bottom: 0; }
.list-row-avatar { width: 34px; height: 34px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 13px/1 var(--font-display); flex-shrink: 0; }
.list-row-info { flex: 1; min-width: 0; }
.list-row-title { font: 500 13px/1 var(--font-body); display: flex; align-items: center; gap: 6px; }
.list-row-detail { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 2px; }

.card-footer { padding: 10px 20px; border-top: 1px solid var(--border); text-align: center; }

/* RX items */
.rx-item { display: flex; align-items: center; justify-content: space-between; padding: 10px 14px; background: var(--accent-bg); border-radius: 8px; margin-bottom: 6px; }
.rx-item:last-child { margin-bottom: 0; }
.rx-item-info { flex: 1; }
.rx-item-name { font: 500 13px/1 var(--font-body); }
.rx-item-meta { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 2px; }

/* Notices */
.notice-row { display: flex; align-items: flex-start; gap: 10px; padding: 10px 0; border-bottom: 1px solid var(--border); }
.notice-row.no-border { border-bottom: 0; }
.notice-dot { width: 6px; height: 6px; border-radius: 50%; margin-top: 6px; flex-shrink: 0; }
.notice-dot.unread { background: var(--accent); }
.notice-dot.read { background: var(--border); }
.notice-content { flex: 1; }
.notice-text { font: 500 13px/1.4 var(--font-body); }
.notice-time { font: 400 11px/1 var(--font-body); color: var(--muted); margin-top: 3px; }

/* Quick actions */
.quick-actions { display: flex; flex-direction: column; gap: 8px; }
.action-btn { justify-content: center; width: 100%; }
</style>
