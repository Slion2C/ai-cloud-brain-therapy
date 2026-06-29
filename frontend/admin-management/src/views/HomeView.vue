<template>
  <div>
    <!-- ====== 拓扑加载状态 ====== -->
    <div v-if="pageLoading" class="state-box">
      <div class="spinner" aria-label="加载中…"></div>
      <p style="margin-top:12px;color:var(--muted);">正在加载运营数据…</p>
    </div>

    <template v-else>
      <!-- ====== 顶部统计卡片（来自 overview API） ====== -->
      <div class="stat-grid" role="group" aria-label="系统概览">
        <div v-for="(card, i) in statCards" :key="i" class="stat-card fade-in" :style="{ animationDelay: i * 0.06 + 's' }">
          <div class="stat-icon" :class="card.color" aria-hidden="true" v-html="card.icon"></div>
          <div class="stat-number" role="status">{{ card.value }}</div>
          <div class="stat-label">{{ card.label }}</div>
          <div class="stat-trend" :class="card.trendClass || ''">{{ card.trend }}</div>
        </div>
      </div>

      <!-- ====== 中间两列布局 ====== -->
      <div class="grid-2-1">
        <!-- 左列 -->
        <div class="left-col-stack">
          <!-- 医生接诊排行 -->
          <div class="section-card">
            <div class="section-title">
              医生接诊排行
              <span class="section-badge">本月</span>
            </div>
            <div class="section-body" style="padding:0 20px 8px;">
              <div v-if="doctorRankings.length === 0" class="state-box" style="padding:24px;">
                <p>暂无数据</p>
              </div>
              <div v-else v-for="(doc, i) in doctorRankings.slice(0, 6)" :key="doc.doctorId" class="doctor-row" :class="{ 'no-border': i === Math.min(doctorRankings.length, 6) - 1 }">
                <div class="doctor-rank">#{{ i + 1 }}</div>
                <div class="doctor-info">
                  <span class="doctor-name">{{ doc.doctorName }}</span>
                  <span class="doctor-dept">{{ doc.departmentName }}</span>
                </div>
                <div class="doctor-stat">
                  <span class="doctor-count">{{ doc.visitCount }}</span>
                  <span class="doctor-count-label">接诊</span>
                </div>
                <div class="doctor-bar-wrap">
                  <div class="progress-bar">
                    <div class="fill" :style="{ width: Math.round(doc.completionRate * 100) + '%' }"></div>
                  </div>
                  <span class="doctor-rate">{{ Math.round(doc.completionRate * 100) }}%</span>
                </div>
              </div>
            </div>
          </div>

          <!-- 科室门诊分布 -->
          <div class="section-card">
            <div class="section-title">
              科室门诊分布
              <span class="section-badge">统计</span>
            </div>
            <div class="section-body" style="padding:0 20px 8px;">
              <div v-if="deptStats.length === 0" class="state-box" style="padding:24px;">
                <p>暂无数据</p>
              </div>
              <div v-else class="mini-table">
                <div class="mini-table-header">
                  <span class="mt-col-name">科室</span>
                  <span class="mt-col-num">挂号</span>
                  <span class="mt-col-num">完成</span>
                  <span class="mt-col-num">处方</span>
                  <span class="mt-col-num">检查</span>
                </div>
                <div v-for="(dept, i) in deptStats" :key="dept.departmentId" class="mini-table-row" :class="{ 'no-border': i === deptStats.length - 1 }">
                  <span class="mt-col-name">{{ dept.departmentName }}</span>
                  <span class="mt-col-num">{{ dept.visitCount }}</span>
                  <span class="mt-col-num">{{ dept.completedVisitCount }}</span>
                  <span class="mt-col-num">{{ dept.prescriptionCount }}</span>
                  <span class="mt-col-num">{{ dept.examOrderCount + dept.labOrderCount }}</span>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- 右列 -->
        <div class="right-col-stack">
          <!-- 检查检验概况 -->
          <div class="section-card">
            <div class="section-title">检查检验概况</div>
            <div class="section-body">
              <div v-if="!inspectionData" class="state-box" style="padding:20px;"><p>暂无数据</p></div>
              <template v-else>
                <div class="two-stat-row">
                  <div class="two-stat-item">
                    <span class="two-stat-value">{{ inspectionData.examCompletedCount }}/{{ inspectionData.examOrderCount }}</span>
                    <span class="two-stat-label">影像检查</span>
                  </div>
                  <div class="two-stat-item">
                    <span class="two-stat-value">{{ inspectionData.labCompletedCount }}/{{ inspectionData.labOrderCount }}</span>
                    <span class="two-stat-label">检验项目</span>
                  </div>
                </div>
                <div class="single-stat-row">
                  <span class="single-stat-label">完成率</span>
                  <div class="single-bar-wrap">
                    <div class="progress-bar">
                      <div class="fill" :style="{ width: Math.round(inspectionData.completionRate * 100) + '%' }"></div>
                    </div>
                  </div>
                  <span class="single-stat-pct">{{ Math.round(inspectionData.completionRate * 100) }}%</span>
                </div>
                <div v-if="inspectionData.abnormalResultCount > 0" class="alert alert-warning mt-sm">
                  异常结果 {{ inspectionData.abnormalResultCount }} 项
                </div>
              </template>
            </div>
          </div>

          <!-- 药房库存预警 -->
          <div class="section-card">
            <div class="section-title">药房库存预警</div>
            <div class="section-body">
              <div v-if="!pharmacyData" class="state-box" style="padding:20px;"><p>暂无数据</p></div>
              <template v-else>
                <div class="warning-stack">
                  <div class="warning-item" :class="{ warn: pharmacyData.inventoryWarningCount > 0 }">
                    <span class="warning-dot"></span>
                    <span>库存预警 <strong>{{ pharmacyData.inventoryWarningCount }}</strong> 项</span>
                  </div>
                  <div class="warning-item" :class="{ warn: pharmacyData.nearExpireBatchCount > 0 }">
                    <span class="warning-dot"></span>
                    <span>近效期 <strong>{{ pharmacyData.nearExpireBatchCount }}</strong> 批</span>
                  </div>
                  <div class="warning-item" :class="{ danger: pharmacyData.expiredBatchCount > 0 }">
                    <span class="warning-dot"></span>
                    <span>已过期 <strong>{{ pharmacyData.expiredBatchCount }}</strong> 批</span>
                  </div>
                </div>
              </template>
            </div>
          </div>

          <!-- 设备运行状况 -->
          <div class="section-card">
            <div class="section-title">设备运行状况</div>
            <div class="section-body">
              <div v-if="!deviceData" class="state-box" style="padding:20px;"><p>暂无数据</p></div>
              <template v-else>
                <div class="two-stat-row">
                  <div class="two-stat-item">
                    <span class="two-stat-value">{{ deviceData.totalDevices }}</span>
                    <span class="two-stat-label">设备总数</span>
                  </div>
                  <div class="two-stat-item">
                    <span class="two-stat-value">{{ Math.round(deviceData.usageRate * 100) }}%</span>
                    <span class="two-stat-label">使用率</span>
                  </div>
                </div>
                <div class="single-stat-row">
                  <span class="single-stat-label">本月使用</span>
                  <span class="single-stat-value-inline">{{ deviceData.usageCount }} 次</span>
                </div>
                <div class="device-sub-row">
                  <span>维保 {{ deviceData.maintenanceCount }}</span>
                  <span v-if="deviceData.abnormalCount > 0" class="device-abnormal">异常 {{ deviceData.abnormalCount }}</span>
                </div>
              </template>
            </div>
          </div>
        </div>
      </div>

      <!-- ====== Top 常用药品 ====== -->
      <div class="section-card" style="margin-top:20px;">
        <div class="section-title">
          Top 常用药品
          <span class="section-badge">按用量</span>
        </div>
        <div class="section-body">
          <div v-if="!prescriptionData || !prescriptionData.topDrugs || prescriptionData.topDrugs.length === 0" class="state-box" style="padding:24px;">
            <p>暂无数据</p>
          </div>
          <div v-else class="top-drugs-grid">
            <div v-for="(drug, i) in prescriptionData.topDrugs" :key="drug.drugId" class="top-drug-card">
              <div class="top-drug-rank">#{{ i + 1 }}</div>
              <div class="top-drug-body">
                <span class="top-drug-name">{{ drug.drugName }}</span>
                <span class="top-drug-qty">{{ drug.quantity }} {{ drug.unit }}</span>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- ====== 快捷操作 ====== -->
      <div class="section-card" style="margin-top:20px;">
        <div class="section-title">快捷操作</div>
        <div class="section-body quick-actions">
          <router-link to="/users" class="btn btn-secondary action-btn">用户管理</router-link>
          <router-link to="/doctors" class="btn btn-secondary action-btn">医生管理</router-link>
          <router-link to="/system-config" class="btn btn-secondary action-btn">系统配置</router-link>
          <router-link to="/ai-logs" class="btn btn-secondary action-btn">查看 AI 日志</router-link>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import {
  useStatistics, useDoctorRankings, useDepartmentStats,
  usePharmacyStats, useInspectionStats, usePrescriptionStats, useDeviceStats,
} from '@/composables/useStatistics'

const { overview, fetchOverview } = useStatistics()
const { items: doctorRankings, fetch: fetchDocRankings } = useDoctorRankings()
const { items: deptStats, fetch: fetchDeptStats } = useDepartmentStats()
const { data: pharmacyData, fetch: fetchPharmacy } = usePharmacyStats()
const { data: inspectionData, fetch: fetchInspection } = useInspectionStats()
const { data: prescriptionData, fetch: fetchPrescription } = usePrescriptionStats()
const { data: deviceData, fetch: fetchDevice } = useDeviceStats()

const pageLoading = ref(true)

onMounted(async () => {
  await Promise.all([
    fetchOverview(),
    fetchDocRankings(),
    fetchDeptStats(),
    fetchPharmacy(),
    fetchInspection(),
    fetchPrescription(),
    fetchDevice(),
  ])
  pageLoading.value = false
})

// ── 顶部统计卡片 ──
const statCards = computed(() => {
  const o = overview.value
  return [
    {
      value: o?.visitCount?.toLocaleString() ?? '—',
      label: '门诊量',
      trend: '累计挂号人次',
      color: 'accent',
      icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="3" y="2" width="14" height="16" rx="2"/><path d="M7 7h6"/><path d="M7 11h6"/><path d="M7 15h3"/></svg>',
    },
    {
      value: o?.completedVisitCount?.toLocaleString() ?? '—',
      label: '完成门诊',
      trend: '已完成就诊',
      color: 'success',
      icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><circle cx="10" cy="10" r="7"/><path d="M7 10l2 2 4-4"/></svg>',
    },
    {
      value: o?.prescriptionCount?.toLocaleString() ?? '—',
      label: '处方量',
      trend: '累计开立处方',
      color: 'accent',
      icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="5" y="2" width="10" height="16" rx="2"/><path d="M5 8h10"/></svg>',
    },
    {
      value: ((o?.examOrderCount ?? 0) + (o?.labOrderCount ?? 0)).toLocaleString(),
      label: '检查检验',
      trend: '影像 + 检验',
      color: 'info',
      icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><circle cx="10" cy="7" r="3.5"/><path d="M3 18c1.2-3 4-5 7-5s5.8 2 7 5"/></svg>',
    },
    {
      value: o?.pharmacyDispenseCount?.toLocaleString() ?? '—',
      label: '发药量',
      trend: '药房发药',
      color: 'warning',
      icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><path d="M14 2H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2z"/><path d="M9 13l-2-2M9 13l3-3M13 8l-2 2"/></svg>',
    },
    {
      value: o?.highRiskCount?.toLocaleString() ?? '—',
      label: '高风险',
      trend: o?.highRiskCount ? '需立即关注' : '无高风险项',
      trendClass: o?.highRiskCount ? 'down' : 'up',
      color: 'danger',
      icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><path d="M10 2L2 18h16L10 2z"/><path d="M10 8v4"/><path d="M10 14v.5"/></svg>',
    },
  ]
})
</script>

<style scoped>
/* ── 布局 ── */
.left-col-stack, .right-col-stack { display: flex; flex-direction: column; gap: 20px; }
.mt-sm { margin-top: 8px; }

/* ── 区块徽章 ── */
.section-badge {
  margin-left: auto;
  font: 400 10px/1 var(--font-body);
  color: var(--muted);
  background: var(--fg-soft);
  padding: 2px 8px;
  border-radius: 999px;
}

/* ── 医生排行 ── */
.doctor-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 0;
  border-bottom: 1px solid var(--border);
}
.doctor-row.no-border { border-bottom: 0; }
.doctor-rank {
  width: 24px;
  font: 700 13px/1 var(--font-display);
  color: var(--muted);
  text-align: center;
}
.doctor-info { flex: 1; min-width: 0; }
.doctor-name { font: 500 13px/1 var(--font-body); display: block; }
.doctor-dept { font: 400 11px/1 var(--font-body); color: var(--muted); margin-top: 2px; display: block; }
.doctor-stat { text-align: center; margin-right: 8px; }
.doctor-count { font: 700 16px/1 var(--font-display); display: block; }
.doctor-count-label { font: 400 10px/1 var(--font-body); color: var(--muted); display: block; margin-top: 1px; }
.doctor-bar-wrap { display: flex; align-items: center; gap: 6px; min-width: 100px; }
.doctor-bar-wrap .progress-bar { flex: 1; }
.doctor-rate { font: 500 11px/1 var(--font-mono); color: var(--muted); width: 32px; text-align: right; }

/* ── 科室迷你表格 ── */
.mini-table { font-size: 12px; }
.mini-table-header {
  display: flex;
  padding: 8px 0;
  border-bottom: 1px solid var(--border);
  font-weight: 600;
  color: var(--muted);
  letter-spacing: 0.03em;
}
.mini-table-row {
  display: flex;
  padding: 9px 0;
  border-bottom: 1px solid var(--border);
}
.mini-table-row.no-border { border-bottom: 0; }
.mt-col-name { flex: 1; min-width: 0; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.mt-col-num { width: 50px; text-align: right; color: var(--muted); }

/* ── 双值统计行 ── */
.two-stat-row { display: flex; gap: 12px; margin-bottom: 12px; }
.two-stat-item {
  flex: 1;
  text-align: center;
  padding: 12px 8px;
  background: var(--accent-bg);
  border-radius: 8px;
}
.two-stat-value { font: 700 18px/1 var(--font-display); display: block; }
.two-stat-label { font: 400 11px/1 var(--font-body); color: var(--muted); display: block; margin-top: 4px; }

/* ── 单值统计行 ── */
.single-stat-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 0;
}
.single-stat-label { font: 400 12px/1 var(--font-body); color: var(--muted); width: 50px; }
.single-bar-wrap { flex: 1; }
.single-bar-wrap .progress-bar { height: 6px; }
.single-stat-pct { font: 500 12px/1 var(--font-mono); color: var(--muted); width: 36px; text-align: right; }
.single-stat-value-inline { font: 600 14px/1 var(--font-body); }

/* ── 药房预警 ── */
.warning-stack { display: flex; flex-direction: column; gap: 8px; }
.warning-item {
  display: flex;
  align-items: center;
  gap: 8px;
  font: 400 13px/1 var(--font-body);
  padding: 8px 10px;
  background: var(--bg);
  border-radius: 6px;
}
.warning-dot {
  width: 6px; height: 6px; border-radius: 50%;
  background: var(--border); flex-shrink: 0;
}
.warning-item.warn .warning-dot { background: var(--warning); }
.warning-item.danger .warning-dot { background: var(--danger); }
.warning-item strong { font-weight: 600; }

/* ── 设备 ── */
.device-sub-row {
  display: flex;
  justify-content: space-between;
  font: 400 12px/1 var(--font-body);
  color: var(--muted);
  margin-top: 8px;
}
.device-abnormal { color: var(--danger); font-weight: 500; }

/* ── Top 药品 ── */
.top-drugs-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: 10px;
}
.top-drug-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  background: var(--accent-bg);
  border-radius: 8px;
}
.top-drug-rank {
  font: 700 16px/1 var(--font-display);
  color: var(--muted);
  width: 28px;
}
.top-drug-body { flex: 1; }
.top-drug-name { font: 500 13px/1.3 var(--font-body); display: block; }
.top-drug-qty { font: 400 11px/1 var(--font-body); color: var(--muted); display: block; margin-top: 2px; }

/* ── 快捷操作 ── */
.quick-actions { display: flex; gap: 10px; flex-wrap: wrap; }
.action-btn { flex: 1; min-width: 120px; justify-content: center; }
</style>
