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

<script setup lang="ts">// @ts-nocheck
import { ref, onMounted } from 'vue'

const loading = ref(true)
const error = ref(false)

const overview = [
  { value: '↓30%', label: '就诊频率', desc: '较上月改善', success: true },
  { value: '2', label: '本月就诊', desc: '较上月减少 1 次' },
  { value: '低', label: '风险等级', desc: '较上月维持', success: true },
  { value: '0', label: '异常指标', desc: '较上月减少 2 项', success: true },
]

const chartBars = [
  { label: '1月', value: '4 次', height: 80 },
  { label: '2月', value: '3 次', height: 60 },
  { label: '3月', value: '5 次', height: 100 },
  { label: '4月', value: '2 次', height: 40 },
  { label: '5月', value: '1 次', height: 20 },
  { label: '6月', value: '1 次', height: 20 },
]

const kpis = [
  { name: '收缩压', value: '128 mmHg', trend: '趋于正常', status: 'good' },
  { name: '舒张压', value: '85 mmHg', trend: '偏高', status: 'warn' },
  { name: '静息心率', value: '72 bpm', trend: '正常范围', status: 'good' },
  { name: 'BMI', value: '23.5', trend: '正常范围', status: 'good' },
  { name: '空腹血糖', value: '5.2 mmol/L', trend: '正常范围', status: 'good' },
  { name: '总胆固醇', value: '4.8 mmol/L', trend: '临界偏高', status: 'warn' },
]

function retryLoad() {
  error.value = false
  loading.value = true
  setTimeout(() => { loading.value = false }, 600)
}

onMounted(() => {
  setTimeout(() => {
    if (Math.random() > 0.1) {
      loading.value = false
    } else {
      loading.value = false
      error.value = true
    }
  }, 600)
})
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
