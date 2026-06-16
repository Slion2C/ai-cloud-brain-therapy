<template>
  <section class="section">
    <div class="container">

      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <a href="/">首页</a>
          <span class="sep">/</span>
          <span class="current">检查结果</span>
        </nav>
        <h1 class="h1">检查结果</h1>
        <p class="lead">查看您的检验检查报告。</p>
      </div>

      <!-- Loading -->
      <div v-if="loading" class="loading-shell" v-animate>
        <div class="sk-line w-60"></div>
        <div class="sk-line w-40"></div>
        <div class="sk-box h-120"></div>
        <div class="sk-box h-100"></div>
      </div>

      <!-- Error -->
      <div v-else-if="error" class="state-error" v-animate>
        <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <p>加载检查结果失败</p>
        <button class="btn btn-primary" @click="retryLoad">重新加载</button>
      </div>

      <!-- Empty -->
      <div v-else-if="reports.length === 0" class="state-empty" v-animate>
        <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="var(--border)" stroke-width="1.5">
          <rect x="3" y="4" width="18" height="18" rx="2"/><path d="M3 10h18"/><path d="M8 2v4M16 2v4"/>
        </svg>
        <p>暂无检查结果</p>
      </div>

      <!-- Report list -->
      <div v-else class="report-list" v-animate>
        <div v-for="report in reports" :key="report.id" class="report-card" :class="{ abnormal: report.abnormal }">
          <div class="report-head">
            <div class="report-head-left">
              <span class="report-name">{{ report.name }}</span>
              <span class="report-meta">{{ formatDate(report.date) }} · {{ report.dept }}</span>
            </div>
            <span class="badge" :class="report.abnormal ? 'badge-warn' : 'badge-success'">
              {{ report.abnormal ? '有异常指标' : '正常' }}
            </span>
          </div>

          <div class="test-summary">{{ abnormalCount(report.items) }} 项异常</div>
          <div class="test-items">
            <div v-for="item in report.items" :key="item.name" class="test-row" :class="{ abnormal: item.flag }">
              <span class="test-name">{{ item.name }}</span>
              <span class="test-value" :class="{ flagged: item.flag }">
                {{ item.value }}
                <span v-if="item.flag" class="test-flag">{{ item.flag }}</span>
              </span>
              <span class="test-range">{{ item.range }}</span>
            </div>
          </div>

          <div v-if="report.note" class="report-note">
            {{ report.note }}
          </div>
        </div>
      </div>

    </div>
  </section>
</template>

<script setup>
import { ref, onMounted } from 'vue'

const loading = ref(true)
const error = ref(false)

const reports = ref([
  { id: 1, name: '血常规', dept: '呼吸内科', date: '2026-06-16', abnormal: true, note: 'WBC 和 CRP 偏高，提示可能存在细菌感染，建议结合临床判断。', items: [
    { name: '白细胞计数 (WBC)', value: '11.2', flag: '↑', range: '3.5-9.5 ×10⁹/L' },
    { name: '红细胞计数 (RBC)', value: '4.8', flag: '', range: '4.3-5.8 ×10¹²/L' },
    { name: '血红蛋白 (HGB)', value: '145', flag: '', range: '130-175 g/L' },
    { name: '血小板 (PLT)', value: '220', flag: '', range: '125-350 ×10⁹/L' },
    { name: 'C 反应蛋白 (CRP)', value: '18', flag: '↑', range: '<5 mg/L' },
  ]},
  { id: 2, name: '生化全套', dept: '心血管内科', date: '2026-06-03', abnormal: false, items: [
    { name: '谷丙转氨酶 (ALT)', value: '22', flag: '', range: '10-40 U/L' },
    { name: '肌酐 (Cr)', value: '78', flag: '', range: '44-104 μmol/L' },
    { name: '血糖 (GLU)', value: '5.2', flag: '', range: '3.9-6.1 mmol/L' },
    { name: '总胆固醇 (TC)', value: '4.5', flag: '', range: '2.8-5.2 mmol/L' },
  ]},
])

function abnormalCount(items) {
  return items.filter(i => i.flag).length
}

function formatDate(iso) {
  const [y, m, d] = iso.split('-')
  return `${y}/${m}/${d}`
}

function retryLoad() {
  error.value = false
  loading.value = true
  setTimeout(() => { loading.value = false }, 500)
}

onMounted(() => {
  setTimeout(() => {
    if (Math.random() > 0.1) {
      loading.value = false
    } else {
      loading.value = false
      error.value = true
    }
  }, 500)
})
</script>

<style scoped>
/* ═══ Report card ═══ */
.report-list {
  display: flex;
  flex-direction: column;
  gap: var(--gap-md);
}
.report-card {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: var(--gap-lg);
  transition: border-color 0.15s;
}
.report-card:hover { border-color: var(--muted); }
.report-card.abnormal { border-color: color-mix(in oklch, var(--danger) 20%, transparent); }

.report-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--gap-md);
  margin-bottom: var(--gap-md);
}
.report-head-left {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.report-name {
  font-weight: 700;
  font-size: 16px;
  color: var(--fg);
}
.report-meta {
  font-size: 13px;
  color: var(--muted);
}

/* ═══ Test summary ═══ */
.test-summary {
  font-size: 12px;
  color: var(--muted);
  margin-bottom: var(--gap-sm);
  padding-left: 2px;
}

/* ═══ Test items ═══ */
.test-items {
  display: flex;
  flex-direction: column;
}
.test-row {
  display: flex;
  align-items: center;
  gap: var(--gap-md);
  padding: 10px 12px;
  border-radius: var(--radius);
  transition: background 0.12s;
}
.test-row:hover { background: var(--fg-soft); }
.test-row.abnormal {
  background: var(--danger-soft);
  border-radius: var(--radius);
  margin-bottom: 2px;
}
.test-row.abnormal + .test-row:not(.abnormal) {
  margin-top: 2px;
}
.test-name {
  flex: 1;
  font-size: 14px;
  color: var(--fg);
  min-width: 0;
}
.test-value {
  font-size: 14px;
  font-weight: 600;
  min-width: 60px;
  text-align: right;
  font-family: var(--font-mono);
  font-feature-settings: "tnum";
  color: var(--fg);
}
.test-value.flagged { color: var(--danger); }
.test-flag {
  font-size: 12px;
  color: var(--danger);
  margin-left: 1px;
}
.test-range {
  font-size: 12px;
  color: var(--muted);
  min-width: 110px;
  text-align: right;
  flex-shrink: 0;
}

/* ═══ Note ═══ */
.report-note {
  margin-top: var(--gap-md);
  padding: 10px 14px;
  background: var(--accent-bg);
  border-radius: var(--radius);
  font-size: 13px;
  color: var(--fg);
  line-height: 1.5;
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
.state-empty {
  text-align: center;
  padding: 60px 0;
  color: var(--muted);
  font-size: 14px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--gap-md);
}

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
.h-120 { height: 120px; }
.h-100 { height: 100px; }
.w-60 { width: 60%; }
.w-40 { width: 40%; }
@keyframes shimmer {
  0% { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}

/* ═══ Responsive ═══ */
@media (max-width: 640px) {
  .report-card { padding: var(--gap-md); }
  .report-head { flex-direction: column; gap: var(--gap-sm); }
  .test-row { flex-wrap: wrap; gap: 4px; }
  .test-range { width: 100%; text-align: left; }
  .test-row.abnormal { margin-bottom: 2px; padding: 10px var(--gap-md); }
}
</style>
