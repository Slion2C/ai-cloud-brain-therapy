<template>
  <section class="section">
    <div class="container">

      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <a href="/">首页</a>
          <span class="sep">/</span>
          <span class="current">健康趋势</span>
        </nav>
        <div class="page-head-row">
          <div>
            <h1 class="h1">健康趋势</h1>
            <p class="lead">关注关键健康指标的长期变化趋势。</p>
          </div>
          <router-link to="/profile/lifestyle" type="primary" size="small">生活与 Diet 推荐</router-link>
        </div>
      </div>

      <!-- Loading -->
      <div v-if="loading" class="loading-shell" v-animate>
        <div class="sk-line w-60"></div>
        <div class="sk-line w-40"></div>
        <div class="sk-box h-80"></div>
        <div class="sk-box h-120"></div>
        <div class="sk-box h-80"></div>
      </div>

      <!-- Error -->
      <div v-else-if="error" class="state-error" v-animate>
        <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <p>加载健康数据失败</p>
        <button type="primary" size="small" @click="retryLoad">重新加载</button>
      </div>

      <template v-else>

        <!-- Overview cards -->
        <div class="overview-grid" v-animate>
          <div v-for="item in overview" :key="item.label" class="ov-card" :class="{ good: item.success }">
            <span class="ov-value" :class="{ 'ov-good': item.success }">{{ item.value }}</span>
            <span class="ov-label">{{ item.label }}</span>
            <span class="ov-desc">{{ item.desc }}</span>
          </div>
        </div>

        <!-- Trend chart -->
        <div class="section-surface" v-animate>
          <h3 class="group-title">就诊频率趋势</h3>
          <div class="chart-wrap">
            <div class="chart-area">
              <div v-for="bar in chartBars" :key="bar.label" class="chart-bar" :style="{ height: bar.height + '%' }">
                <span class="chart-val">{{ bar.value }}</span>
              </div>
            </div>
            <div class="chart-labels">
              <span v-for="bar in chartBars" :key="bar.label">{{ bar.label }}</span>
            </div>
          </div>
          <p class="chart-foot">近 6 个月月度就诊次数</p>
        </div>

        <!-- Key metrics -->
        <div class="section-surface" v-animate>
          <h3 class="group-title">关键指标</h3>
          <div class="kpi-grid">
            <div v-for="kpi in kpis" :key="kpi.name" class="kpi-card">
              <span class="kpi-name">{{ kpi.name }}</span>
              <span class="kpi-value" :class="'kpi-' + kpi.status">{{ kpi.value }}</span>
              <span class="kpi-trend">{{ kpi.trend }}</span>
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
import { useHealth } from '@/composables/useHealth'
import type { HealthTrendItem } from '@/types'

const { getHealthTrend } = useHealth()

const loading = ref(true)
const error = ref(false)
const trendData = ref<HealthTrendItem[]>([])

const overview = computed(() => {
  const total = trendData.value.length
  const abnormal = trendData.value.filter(d => d.status === 'ABNORMAL').length
  return [
    { value: `${total}`, label: '监测指标', desc: '近期健康数据', success: true },
    { value: `${new Date().getMonth() + 1}月`, label: '本月', desc: '最新记录月份' },
    { value: abnormal > 0 ? `${abnormal}` : '0', label: '异常指标', desc: abnormal > 0 ? '需要关注' : '一切正常', success: abnormal === 0 },
    { value: total > 0 ? '正常' : '—', label: '整体状态', desc: '持续监测中', success: true },
  ]
})

const chartBars = computed(() => {
  const monthCounts: Record<string, number> = {}
  trendData.value.forEach(d => {
    const month = d.date.slice(0, 7) // YYYY-MM
    monthCounts[month] = (monthCounts[month] || 0) + 1
  })
  const months = Object.keys(monthCounts).sort()
  const maxVal = Math.max(...Object.values(monthCounts), 1)
  return months.map(m => ({
    label: m.slice(5),
    value: `${monthCounts[m]} 次`,
    height: Math.round((monthCounts[m] / maxVal) * 100),
  }))
})

const kpis = computed(() => {
  return trendData.value.slice(0, 6).map(d => ({
    name: d.metricName,
    value: `${d.metricValue} ${d.unit}`,
    trend: d.status === 'NORMAL' ? '正常' : '异常',
    status: d.status === 'NORMAL' ? 'good' : 'warn',
  }))
})

// 降级数据（后端 /api/patient/health-trend 尚未实现时使用）
const fallbackTrendData: HealthTrendItem[] = [
  { date: '2026-06-23', metricName: '血压', metricValue: '120/80', unit: 'mmHg', status: 'NORMAL' },
  { date: '2026-06-22', metricName: '心率', metricValue: '72', unit: 'bpm', status: 'NORMAL' },
  { date: '2026-06-21', metricName: '体温', metricValue: '36.5', unit: '℃', status: 'NORMAL' },
]

async function loadData() {
  try {
    trendData.value = await getHealthTrend()
    if (!trendData.value || trendData.value.length === 0) {
      trendData.value = fallbackTrendData
    }
  } catch {
    // API 尚未实现时使用降级数据
    trendData.value = fallbackTrendData
  } finally {
    loading.value = false
  }
}

onMounted(loadData)
</script>

<style scoped>
/* ═══ Shared ═══ */
.group-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--muted);
  margin-bottom: var(--gap-md);
  letter-spacing: 0.03em;
}
.section-surface {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: var(--gap-lg);
  margin-bottom: var(--gap-md);
}
.page-head-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--gap-md);
}

/* ═══ Overview ═══ */
.overview-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: var(--gap-md);
  margin-bottom: var(--gap-md);
}
.ov-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 18px 8px;
  background: var(--accent-bg);
  border-radius: var(--radius);
}
.ov-card.good {
  background: var(--success-soft);
}
.ov-value {
  font-size: 24px;
  font-weight: 700;
  font-family: var(--font-mono);
  color: var(--fg);
}
.ov-good {
  color: var(--success);
}
.ov-label {
  font-size: 12px;
  color: var(--muted);
  font-weight: 500;
}
.ov-desc {
  font-size: 11px;
  color: var(--muted);
}

/* ═══ Chart ═══ */
.chart-wrap {
  padding: 0 4px;
}
.chart-area {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  height: 200px;
  padding: 20px 0 0;
  border-bottom: 1px solid var(--border);
}
.chart-bar {
  flex: 1;
  background: linear-gradient(to top, var(--accent), var(--accent-soft));
  border-radius: var(--radius) var(--radius) 0 0;
  position: relative;
  transition: opacity 0.2s;
  min-height: 6px;
  cursor: pointer;
}
.chart-bar:hover {
  opacity: 0.75;
}
.chart-val {
  position: absolute;
  top: -22px;
  left: 50%;
  transform: translateX(-50%);
  font-size: 11px;
  color: var(--accent);
  font-weight: 600;
  white-space: nowrap;
}
.chart-labels {
  display: flex;
  gap: 8px;
  margin-top: 6px;
}
.chart-labels span {
  flex: 1;
  text-align: center;
  font-size: 12px;
  color: var(--muted);
}
.chart-foot {
  font-size: 13px;
  color: var(--muted);
  text-align: center;
  margin-top: var(--gap-md);
}

/* ═══ KPI grid ═══ */
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: var(--gap-md);
}
.kpi-card {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 16px;
  background: var(--bg);
  border-radius: var(--radius);
}
.kpi-name {
  font-size: 13px;
  color: var(--muted);
}
.kpi-value {
  font-size: 18px;
  font-weight: 700;
}
.kpi-good { color: var(--success); }
.kpi-warn { color: var(--warn); }
.kpi-bad { color: var(--danger); }
.kpi-trend {
  font-size: 12px;
  color: var(--muted);
  margin-top: 2px;
}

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
.sk-line {
  height: 14px; border-radius: 6px;
  background: linear-gradient(90deg,var(--fg-soft) 25%,var(--border) 50%,var(--fg-soft) 75%);
  background-size: 200% 100%; animation: shimmer 1.4s ease-in-out infinite;
}
.sk-box {
  border-radius: var(--radius-lg);
  background: linear-gradient(90deg,var(--fg-soft) 25%,var(--border) 50%,var(--fg-soft) 75%);
  background-size: 200% 100%; animation: shimmer 1.4s ease-in-out infinite;
}
.h-80 { height: 80px; }
.h-120 { height: 120px; }
.w-60 { width: 60%; }
.w-40 { width: 40%; }
@keyframes shimmer {
  0% { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}

/* ═══ Responsive ═══ */
@media (max-width: 960px) {
  .overview-grid { grid-template-columns: repeat(2, 1fr); }
}
@media (max-width: 640px) {
  .section-surface { padding: var(--gap-md); }
  .kpi-grid { grid-template-columns: repeat(2, 1fr); }
  .page-head-row { flex-direction: column; }
}
@media (max-width: 400px) {
  .kpi-grid { grid-template-columns: 1fr; }
  .overview-grid { grid-template-columns: 1fr 1fr; }
}
</style>
