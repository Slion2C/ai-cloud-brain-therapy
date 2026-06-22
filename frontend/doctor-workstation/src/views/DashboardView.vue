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
              <router-link :to="p.to" class="btn btn-sm btn-secondary" aria-label="查看 {{ p.name }} 详情">查看</router-link>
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

<script setup>
import { computed } from 'vue'
import { useRole } from '@/composables/useRole'
import { getOrdersByRole } from '@/data/mockData'

const { currentRole, isRole } = useRole()

// Role-filtered stats
const filteredStats = computed(() => {
  if (isRole('lab') || isRole('imaging')) {
    const pending = getOrdersByRole(currentRole.value).length
    return [
      { value: String(pending), label: '待处理申请', trend: '', color: 'accent',
        icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="3" y="2" width="14" height="16" rx="2"/><path d="M7 7h6"/><path d="M7 11h6"/><path d="M7 15h3"/></svg>' },
    ]
  }
  if (isRole('pharmacy')) {
    return [
      { value: '2', label: '待发药处方', trend: '', color: 'warning',
        icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="5" y="2" width="10" height="16" rx="2"/><path d="M5 8h10"/></svg>' },
    ]
  }
  return stats
})

const stats = [
  { value: '12', label: '今日待诊人数', trend: '↑ 较昨日 +2', trendClass: 'up', color: 'accent',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="3" y="2" width="14" height="16" rx="2"/><path d="M7 7h6"/><path d="M7 11h6"/><path d="M7 15h3"/></svg>' },
  { value: '28', label: '已完成就诊', trend: '', color: 'success', progress: 70,
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><path d="M4 10l4 4 8-8"/></svg>' },
  { value: '3', label: '高风险提醒', trend: '需立即关注', trendClass: 'down', color: 'danger',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><path d="M10 2L2 18h16L10 2z"/><path d="M10 8v4"/><path d="M10 14v.5"/></svg>' },
  { value: '5', label: '待处理处方审核', trend: '等待 AI 审核', color: 'warning',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="5" y="2" width="10" height="16" rx="2"/><path d="M5 8h10"/></svg>' },
]

const recentPatients = [
  { name: '王建国', badge: '高风险', badgeClass: 'badge-danger', detail: '男 · 67岁 · 突发性头痛伴呕吐 2h', to: '/patient-detail?id=wg001' },
  { name: '李秀英', badge: '', detail: '女 · 52岁 · 右侧肢体麻木 3天', to: '/patient-detail?id=lxy002' },
  { name: '陈志强', badge: '待诊', badgeClass: 'badge-warning', detail: '男 · 43岁 · 反复头晕 1周', to: '/patient-detail?id=czq003' },
  { name: '赵丽华', badge: '已完成', badgeClass: 'badge-success', detail: '女 · 35岁 · 睡眠障碍 2月', to: '/patient-detail?id=zlh004' },
]

const pendingRx = [
  { drug: '阿司匹林肠溶片 100mg', patient: '王建国', duration: '30天用量', badge: '待审核', badgeClass: 'badge-warning' },
  { drug: '氯吡格雷 75mg', patient: '李秀英', duration: '14天用量', badge: '待审核', badgeClass: 'badge-warning' },
  { drug: '硝苯地平控释片 30mg', patient: '陈志强', duration: '28天用量', badge: '待审核', badgeClass: 'badge-info' },
]

const notices = [
  { title: 'AI 分诊提醒: 患者王建国分诊为高危，建议优先接诊', time: '10 分钟前', unread: true },
  { title: '处方审核完成: 患者张伟的处方已通过 AI 审核', time: '25 分钟前', unread: true },
  { title: '系统通知: 今日下午 14:30 有科室例会', time: '1 小时前', unread: false },
  { title: 'AI 病历生成完成: 患者李秀英的病历已生成待确认', time: '2 小时前', unread: false },
  { title: '排班提醒: 您本周五有门诊排班调整', time: '昨天', unread: false },
]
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
