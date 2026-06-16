<template>
  <section class="section">
    <div class="container stack" style="gap: var(--gap-lg);">
      <div class="fade-in">
        <p class="eyebrow">健康变化趋势</p>
        <h1 class="h2">健康趋势</h1>
        <p class="lead">关注您身体的长期变化趋势，了解健康状况的改善或需要注意的指标。</p>
      </div>

      <div v-if="loading" class="state-container">
        <div class="spinner" style="width:40px;height:40px;border-width:3px;"></div>
        <p style="color:var(--muted);margin-top:16px;">加载健康数据…</p>
      </div>

      <template v-else>
        <!-- 概览卡 -->
        <div class="card fade-in">
          <div class="trend-overview">
            <div v-for="(item, i) in overview" :key="i" :class="['overview-card', item.success ? 'overview-success' : '']">
              <div class="overview-value" :class="item.success ? 'color-success' : ''">{{ item.value }}</div>
              <div class="overview-label">{{ item.label }}</div>
              <div class="overview-desc">{{ item.desc }}</div>
            </div>
          </div>
        </div>

        <!-- 模拟趋势图 -->
        <div class="card fade-in">
          <h3 class="h3" style="margin-bottom:var(--gap-md)">症状指数趋势</h3>
          <div class="chart-area">
            <div v-for="(bar, i) in chartBars" :key="i" class="chart-bar" :style="{ height: bar.height + '%' }" :title="bar.label">
              <span class="chart-tooltip">{{ bar.value }}</span>
            </div>
          </div>
          <div class="chart-labels">
            <span v-for="(bar, i) in chartBars" :key="i">{{ bar.label }}</span>
          </div>
          <p style="font-size:13px;color:var(--muted);margin-top:var(--gap-md);text-align:center;">近 6 个月症状指数变化（数值越低越好）</p>
        </div>

        <!-- 详细指标 -->
        <div class="card fade-in">
          <h3 class="h3" style="margin-bottom:var(--gap-md)">关键指标</h3>
          <div class="kpi-grid">
            <div v-for="kpi in kpis" :key="kpi.name" class="kpi-card">
              <div class="kpi-name">{{ kpi.name }}</div>
              <div class="kpi-value" :class="kpi.status === 'good' ? 'kpi-good' : kpi.status === 'warn' ? 'kpi-warn' : 'kpi-bad'">{{ kpi.value }}</div>
              <div class="kpi-trend">{{ kpi.trend }}</div>
            </div>
          </div>
        </div>

        <div class="fade-in" style="text-align:center;">
          <router-link to="/profile" class="btn btn-ghost">← 返回个人中心</router-link>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup>
import { ref, onMounted } from 'vue'

const loading = ref(true)

const overview = [
  { value: '↓30%', label: '症状指数', desc: '较上月改善', success: true },
  { value: '2', label: '本月就诊', desc: '较上月减少 1 次' },
  { value: '低', label: '风险等级', desc: '较上月维持', success: true },
  { value: '0', label: '异常指标', desc: '较上月减少 2 项', success: true },
]

const chartBars = [
  { label: '1月', value: '65%', height: 65 },
  { label: '2月', value: '58%', height: 58 },
  { label: '3月', value: '70%', height: 70 },
  { label: '4月', value: '45%', height: 45 },
  { label: '5月', value: '35%', height: 35 },
  { label: '6月', value: '28%', height: 28 },
]

const kpis = [
  { name: '收缩压', value: '128 mmHg', trend: '趋于正常', status: 'good' },
  { name: '舒张压', value: '85 mmHg', trend: '偏高', status: 'warn' },
  { name: '静息心率', value: '72 bpm', trend: '正常范围', status: 'good' },
  { name: 'BMI', value: '23.5', trend: '正常范围', status: 'good' },
  { name: '空腹血糖', value: '5.2 mmol/L', trend: '正常范围', status: 'good' },
  { name: '总胆固醇', value: '4.8 mmol/L', trend: '临界偏高', status: 'warn' },
]

onMounted(() => { setTimeout(() => { loading.value = false }, 700) })
</script>

<style scoped>
.state-container { text-align: center; padding: 80px 0; display: flex; flex-direction: column; align-items: center; }

.trend-overview { display: grid; grid-template-columns: repeat(4, 1fr); gap: var(--gap-md); text-align: center; }
.overview-card { padding: 16px 8px; background: var(--accent-bg); border-radius: var(--radius); }
.overview-success { background: var(--success-soft); }
.overview-value { font-size: 24px; font-weight: 700; font-family: var(--font-mono); }
.color-success { color: var(--success); }
.overview-label { font-size: 12px; color: var(--muted); margin-top: 4px; }
.overview-desc { font-size: 11px; color: var(--muted); margin-top: 2px; }

.chart-area { display: flex; align-items: flex-end; gap: 8px; height: 200px; padding: 20px 0; border-bottom: 1px solid var(--border); }
.chart-bar { flex: 1; background: linear-gradient(to top, var(--accent), var(--accent-soft)); border-radius: var(--radius) var(--radius) 0 0; position: relative; transition: height 0.5s; min-height: 10px; cursor: pointer; }
.chart-bar:hover { opacity: 0.8; }
.chart-tooltip { position: absolute; top: -24px; left: 50%; transform: translateX(-50%); font-size: 11px; color: var(--accent); font-weight: 600; white-space: nowrap; }
.chart-labels { display: flex; gap: 8px; }
.chart-labels span { flex: 1; text-align: center; font-size: 12px; color: var(--muted); }

.kpi-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: var(--gap-md); }
.kpi-card { padding: 16px; background: var(--bg); border-radius: var(--radius); }
.kpi-name { font-size: 13px; color: var(--muted); margin-bottom: 4px; }
.kpi-value { font-size: 18px; font-weight: 700; }
.kpi-good { color: var(--success); }
.kpi-warn { color: var(--warn); }
.kpi-bad { color: var(--danger); }
.kpi-trend { font-size: 12px; color: var(--muted); margin-top: 4px; }

@media (max-width: 800px) {
  .trend-overview { grid-template-columns: repeat(2, 1fr); }
  .kpi-grid { grid-template-columns: repeat(2, 1fr); }
}
@media (max-width: 540px) { .kpi-grid { grid-template-columns: 1fr; } }
</style>
