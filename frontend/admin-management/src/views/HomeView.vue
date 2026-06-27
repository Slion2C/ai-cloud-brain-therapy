<template>
  <div>
    <!-- Stat cards -->
    <div class="stat-grid" role="group" aria-label="系统概览">
      <div v-for="(stat, i) in stats" :key="i" class="stat-card fade-in" :style="{ animationDelay: i * 0.06 + 's' }">
        <div class="stat-icon" :class="stat.color" aria-hidden="true" v-html="stat.icon"></div>
        <div class="stat-number" role="status">{{ stat.value }}</div>
        <div class="stat-label">{{ stat.label }}</div>
        <div class="stat-trend" :class="stat.trendClass || ''">{{ stat.trend }}</div>
      </div>
    </div>

    <div class="grid-2-1">
      <!-- Left Column -->
      <div class="left-col-stack">
        <!-- AI 调用趋势 -->
        <div class="section-card">
          <div class="section-title">AI 调用情况</div>
          <div class="section-body">
            <div class="ai-summary">
              <div class="ai-summary-item">
                <span class="ai-num">{{ dashboardStats.aiCallCount }}</span>
                <span class="ai-label">总调用次数</span>
              </div>
              <div class="ai-summary-item">
                <span class="ai-num text-danger">{{ dashboardStats.aiFailCount }}</span>
                <span class="ai-label">失败次数</span>
              </div>
              <div class="ai-summary-item">
                <span class="ai-num text-success">{{ successRate }}%</span>
                <span class="ai-label">成功率</span>
              </div>
            </div>
            <div class="module-stats">
              <div v-for="(m, i) in moduleStats" :key="i" class="module-row">
                <span class="module-name">{{ m.name }}</span>
                <div class="module-bar-wrap">
                  <div class="progress-bar">
                    <div class="fill" :style="{ width: m.pct + '%' }"></div>
                  </div>
                </div>
                <span class="module-count">{{ m.count }}</span>
              </div>
            </div>
          </div>
        </div>

        <!-- 高风险处方提醒 -->
        <div class="section-card">
          <div class="section-title">⚠ 高风险处方提醒</div>
          <div class="section-body">
            <div v-if="highRiskRx.length > 0">
              <div v-for="(rx, i) in highRiskRx" :key="i" class="rx-item">
                <div class="rx-item-info">
                  <div class="rx-item-name">{{ rx.drug }}</div>
                  <div class="rx-item-meta">患者: {{ rx.patient }} · 医生: {{ rx.doctor }} · {{ rx.date }}</div>
                </div>
                <span class="badge badge-danger">高风险</span>
              </div>
            </div>
            <div v-else class="state-box" style="padding:24px;">
              <h3>暂无高风险处方</h3>
              <p>所有处方均通过 AI 审核</p>
            </div>
          </div>
        </div>
      </div>

      <!-- Right Column -->
      <div class="right-col-stack">
        <!-- 待处理事项 -->
        <div class="section-card">
          <div class="section-title">待处理系统事项</div>
          <div class="section-body card-list-body">
            <div v-for="(item, i) in pendingItems" :key="i" class="notice-row" :class="{ 'no-border': i === pendingItems.length - 1 }">
              <span class="notice-dot" :class="item.urgent ? 'unread' : 'read'" aria-hidden="true"></span>
              <div class="notice-content">
                <div class="notice-text">{{ item.title }}</div>
                <div class="notice-time">{{ item.time }}</div>
              </div>
            </div>
          </div>
        </div>
        <!-- 快捷操作 -->
        <div class="section-card">
          <div class="section-title">快捷操作</div>
          <div class="section-body quick-actions">
            <router-link to="/users" class="btn btn-secondary action-btn">用户管理</router-link>
            <router-link to="/doctors" class="btn btn-secondary action-btn">医生管理</router-link>
            <router-link to="/system-config" class="btn btn-secondary action-btn">系统配置</router-link>
            <router-link to="/ai-logs" class="btn btn-secondary action-btn">查看 AI 日志</router-link>
          </div>
        </div>
      </div>
    </div>

    <!-- 今日运营数据 -->
    <div class="section-card" style="margin-top:24px;">
      <div class="section-title">今日运营数据</div>
      <div class="section-body">
        <div class="op-stats-grid">
          <div v-for="(item, i) in operationStats" :key="i" class="op-stat-card">
            <div class="op-stat-value">{{ item.value }}</div>
            <div class="op-stat-label">{{ item.label }}</div>
          </div>
        </div>
      </div>
    </div>

    <!-- 快捷统计入口 -->
    <div class="section-card" style="margin-top:20px;">
      <div class="section-title">快捷统计入口</div>
      <div class="section-body">
        <div class="quick-links-grid">
          <el-card v-for="(link, i) in quickLinks" :key="i" shadow="hover" class="quick-link-card">
            <router-link :to="link.to" class="ql-link">
              <div class="ql-icon" v-html="link.icon"></div>
              <div class="ql-title">{{ link.title }}</div>
              <div class="ql-desc">{{ link.desc }}</div>
            </router-link>
          </el-card>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { mockDepartments } from '@/data/mockData'
import { useStatistics, useDoctorRankings, useDepartmentStats, usePharmacyStats } from '@/composables/useStatistics'

const { overview, fetchOverview } = useStatistics()
const { items: doctorRankings, fetch: fetchDocRankings } = useDoctorRankings()
const { items: deptStats, fetch: fetchDeptStats } = useDepartmentStats()
const { data: pharmacyStats, fetch: fetchPharmacy } = usePharmacyStats()

// 向后兼容：保留 dashboardStats 作为本地数据
const dashboardStats = {
  aiCallCount: 4892,
  aiFailCount: 37,
  totalUsers: 15420,
  totalDoctors: 86,
  todayRegistrations: 326,
  highRiskPrescriptions: 5,
}

const successRate = computed(() => {
  const total = dashboardStats.aiCallCount
  const fails = dashboardStats.aiFailCount
  return total > 0 ? Math.round((total - fails) / total * 100) : 0
})

onMounted(() => {
  fetchOverview()
  fetchDocRankings()
  fetchDeptStats()
  fetchPharmacy()
})

const stats = [
  { value: dashboardStats.totalUsers.toLocaleString(), label: '用户总数', trend: '全院注册用户', color: 'accent',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><circle cx="10" cy="7" r="3.5"/><path d="M3 18c1.2-3 4-5 7-5s5.8 2 7 5"/></svg>' },
  { value: dashboardStats.totalDoctors, label: '医生总数', trend: '覆盖 ' + mockDepartments.length + ' 个科室', color: 'success',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><path d="M14 2H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2z"/><path d="M9 13l-2-2M9 13l3-3M13 8l-2 2"/></svg>' },
  { value: dashboardStats.todayRegistrations, label: '今日挂号数', trend: '截至今日 ' + new Date().toLocaleTimeString('zh-CN', {hour:'2-digit',minute:'2-digit'}), color: 'info',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="3" y="2" width="14" height="16" rx="2"/><path d="M7 7h6"/><path d="M7 11h6"/><path d="M7 15h3"/></svg>' },
  { value: dashboardStats.aiCallCount.toLocaleString(), label: 'AI 调用次数', trend: '累计调用', color: 'accent',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><circle cx="10" cy="10" r="7"/><path d="M10 7v4"/><path d="M10 14v.5"/></svg>' },
  { value: dashboardStats.aiFailCount, label: 'AI 失败次数', trend: successRate.value + '% 成功率', trendClass: dashboardStats.aiFailCount > 50 ? 'down' : 'up', color: 'danger',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><path d="M10 2L2 18h16L10 2z"/><path d="M10 8v4"/><path d="M10 14v.5"/></svg>' },
  { value: dashboardStats.highRiskPrescriptions, label: '高风险处方提醒', trend: '需立即关注', trendClass: 'down', color: 'warning',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="5" y="2" width="10" height="16" rx="2"/><path d="M5 8h10"/></svg>' },
]

const moduleStats = [
  { name: '智能分诊', count: 486, pct: 100 },
  { name: 'AI 辅助诊断', count: 352, pct: 72 },
  { name: '处方审核', count: 298, pct: 61 },
  { name: '智能病历', count: 215, pct: 44 },
  { name: '风险预警', count: 177, pct: 36 },
]

const highRiskRx = [
  { drug: '阿替普酶 50mg', patient: '刘伟', doctor: '张明远', date: '2026-06-16' },
  { drug: '阿司匹林肠溶片 100mg', patient: '王建国', doctor: '张明远', date: '2026-06-16' },
]

const pendingItems = [
  { title: '知识库文档《AI 辅助诊疗系统说明文档》分片处理中', time: '10 分钟前', urgent: true },
  { title: '药品阿替普酶库存不足 (剩余 5 支)', time: '30 分钟前', urgent: true },
  { title: 'AI 日志中有 3 条调用失败记录待排查', time: '1 小时前', urgent: false },
  { title: '系统配置备份任务已成功完成', time: '2 小时前', urgent: false },
  { title: '新增医生黄婷待分配科室权限', time: '昨天', urgent: false },
]

const operationStats = computed(() => [
  { value: overview?.todayRegistrations ?? 0, label: '今日挂号' },
  { value: overview?.todayConsultations ?? 0, label: '今日就诊' },
  { value: overview?.todayPrescriptions ?? 0, label: '今日处方' },
  { value: overview?.activeDoctors ?? 0, label: '在岗医生' },
  { value: overview?.pendingReviews ?? 0, label: '待审核' },
  { value: (overview?.highRiskPrescriptions ?? 0) > 0 ? (overview?.highRiskPrescriptions ?? 0) + ' 项' : 0, label: '高风险处方' },
])

const quickLinks = [
  { title: '门诊量趋势', desc: '查看各科室门诊量变化趋势', to: '/statistics/visits',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" width="24" height="24"><path d="M3 3v18h18"/><path d="M7 16l4-8 4 4 4-6"/></svg>' },
  { title: '科室分布', desc: '科室挂号与收入统计', to: '/statistics/departments',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" width="24" height="24"><rect x="3" y="3" width="7" height="18"/><rect x="14" y="8" width="7" height="13"/></svg>' },
  { title: '医生排行', desc: '医生接诊量及完成率排行', to: '/statistics/doctors',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" width="24" height="24"><circle cx="12" cy="8" r="4"/><path d="M4 21c1.5-4 4.5-6 8-6s6.5 2 8 6"/></svg>' },
  { title: '处方风险', desc: '高风险处方及用药安全监控', to: '/statistics/prescriptions',
    icon: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" width="24" height="24"><rect x="6" y="2" width="12" height="20" rx="2"/><path d="M9 12h6"/><path d="M9 16h4"/><path d="M9 8h6"/></svg>' },
]
</script>

<style scoped>
.left-col-stack, .right-col-stack { display: flex; flex-direction: column; gap: 20px; }
.text-danger { color: var(--danger); }
.text-success { color: var(--success); }

.ai-summary { display: flex; gap: 24px; margin-bottom: 20px; }
.ai-summary-item { text-align: center; flex: 1; padding: 12px; background: var(--accent-bg); border-radius: 8px; }
.ai-num { font: 700 24px/1 var(--font-display); display: block; }
.ai-label { font: 400 11px/1 var(--font-body); color: var(--muted); display: block; margin-top: 4px; }

.module-stats { display: flex; flex-direction: column; gap: 8px; }
.module-row { display: flex; align-items: center; gap: 10px; font-size: 12px; }
.module-name { width: 80px; color: var(--fg); white-space: nowrap; }
.module-bar-wrap { flex: 1; }
.module-count { width: 36px; text-align: right; color: var(--muted); font-weight: 500; }

.rx-item { display: flex; align-items: center; justify-content: space-between; padding: 10px 14px; background: var(--accent-bg); border-radius: 8px; margin-bottom: 6px; }
.rx-item:last-child { margin-bottom: 0; }
.rx-item-info { flex: 1; }
.rx-item-name { font: 500 13px/1 var(--font-body); }
.rx-item-meta { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 2px; }

.notice-row { display: flex; align-items: flex-start; gap: 10px; padding: 10px 0; border-bottom: 1px solid var(--border); }
.notice-row.no-border { border-bottom: 0; }
.notice-dot { width: 6px; height: 6px; border-radius: 50%; margin-top: 6px; flex-shrink: 0; }
.notice-dot.unread { background: var(--accent); }
.notice-dot.read { background: var(--border); }
.notice-content { flex: 1; }
.notice-text { font: 500 13px/1.4 var(--font-body); }
.notice-time { font: 400 11px/1 var(--font-body); color: var(--muted); margin-top: 3px; }

.quick-actions { display: flex; flex-direction: column; gap: 8px; }
.action-btn { justify-content: center; width: 100%; }

.card-list-body { padding: 0 20px; }

.op-stats-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(130px, 1fr));
  gap: 12px;
}
.op-stat-card {
  text-align: center;
  padding: 16px 12px;
  background: var(--accent-bg);
  border-radius: 8px;
}
.op-stat-value {
  font: 700 22px/1 var(--font-display);
  color: var(--accent);
}
.op-stat-label {
  font: 400 12px/1 var(--font-body);
  color: var(--muted);
  margin-top: 6px;
}
.quick-links-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 16px;
}
.quick-link-card {
  cursor: pointer;
}
.quick-link-card :deep(.el-card__body) {
  padding: 20px;
}
.ql-link {
  text-decoration: none;
  color: inherit;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
}
.ql-icon {
  width: 40px;
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--accent-bg);
  border-radius: 10px;
  color: var(--accent);
  margin-bottom: 10px;
}
.ql-title {
  font: 600 14px/1 var(--font-display);
  color: var(--fg);
  margin-bottom: 4px;
}
.ql-desc {
  font: 400 11px/1.4 var(--font-body);
  color: var(--muted);
}
</style>
