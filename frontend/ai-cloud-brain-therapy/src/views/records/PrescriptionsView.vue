<template>
  <section class="section">
    <div class="container">

      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <a href="/">首页</a>
          <span class="sep">/</span>
          <span class="current">处方记录</span>
        </nav>
        <h1 class="h1">处方记录</h1>
        <p class="lead">查看您的处方信息和用药提醒。</p>
      </div>

      <!-- Loading -->
      <div v-if="loading" class="loading-shell" v-animate>
        <div class="sk-line w-60"></div>
        <div class="sk-line w-40"></div>
        <div class="sk-box h-100"></div>
        <div class="sk-box h-100"></div>
      </div>

      <!-- Error -->
      <div v-else-if="error" class="state-error" v-animate>
        <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <p>加载处方记录失败</p>
        <button class="btn btn-primary" @click="retryLoad">重新加载</button>
      </div>

      <!-- Empty -->
      <div v-else-if="prescriptions.length === 0" class="state-empty" v-animate>
        <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="var(--border)" stroke-width="1.5">
          <rect x="3" y="4" width="18" height="18" rx="2"/><path d="M3 10h18"/><path d="M8 2v4M16 2v4"/>
        </svg>
        <p>暂无处方记录</p>
      </div>

      <!-- Prescription list -->
      <div v-else class="rx-list">
        <div v-for="(rx, i) in prescriptions" :key="rx.id" class="rx-row" :class="rx.status" :style="{ '--i': i }">
          <!-- Header -->
          <div class="rx-head">
            <span class="status-pill" :class="rx.status">{{ rx.statusLabel }}</span>
            <div class="rx-head-right">
              <span class="rx-no">处方 <span class="rx-num">#{{ rx.no }}</span></span>
              <span class="rx-meta">{{ rx.dept }} · {{ rx.doctor }} · {{ formatDate(rx.date) }}</span>
            </div>
          </div>

          <!-- Medications -->
          <div class="rx-meds">
            <div v-for="med in rx.medications" :key="med.name" class="med-item">
              <span class="med-bullet"></span>
              <span class="med-name">{{ med.name }}</span>
              <span class="med-detail">{{ med.dosage }} · {{ med.frequency }}</span>
            </div>
          </div>

          <!-- Footer -->
          <div class="rx-foot">
            <span class="badge badge-neutral">AI 审核</span>
            <span v-if="rx.status === 'pending'" class="rx-remain">{{ rx.remaining }} 天后到期</span>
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

const prescriptions = ref([
  { id: 1, no: 'RX20260616001', dept: '呼吸内科', doctor: '李敏', date: '2026-06-16', status: 'pending', statusLabel: '待取药', remaining: 2, medications: [
    { name: '硝苯地平缓释片', dosage: '30mg', frequency: '每日一次 · 口服' },
    { name: '阿莫西林胶囊', dosage: '0.5g', frequency: '每日三次 · 口服' },
    { name: '氨溴索片', dosage: '30mg', frequency: '每日两次 · 口服' },
  ]},
  { id: 2, no: 'RX20260603002', dept: '心血管内科', doctor: '赵强', date: '2026-06-03', status: 'done', statusLabel: '已完成', remaining: 0, medications: [
    { name: '硝苯地平缓释片', dosage: '30mg', frequency: '每日一次 · 口服' },
  ]},
])

function statusClass(status) {
  return status === 'pending' ? 'badge-warn' : 'badge-success'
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
/* ═══ Prescription list ═══ */
.rx-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.rx-row {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: var(--gap-lg);
  transition: border-color 0.15s, transform 0.15s, background 0.15s;
  animation: rxEntrance 0.5s var(--ease-out-quart) both;
  animation-delay: calc(var(--i, 0) * 0.08s);
}
.rx-row:hover {
  border-color: var(--muted);
  transform: translateX(3px);
}
.rx-row:active {
  transform: translateX(3px) scale(0.99);
}
@keyframes rxEntrance {
  from { opacity: 0; transform: translateY(16px); }
  to   { opacity: 1; transform: translateY(0); }
}

/* Pending rx gets accent tint */
.rx-row.pending {
  background: var(--accent-light);
}

/* ═══ Status pill ═══ */
.status-pill {
  display: inline-flex;
  align-items: center;
  padding: 5px 14px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
  letter-spacing: 0.03em;
  flex-shrink: 0;
}
.status-pill.pending {
  background: var(--warn-soft);
  color: var(--warn);
  animation: pillPulse 2s ease-in-out 0.5s 3;
}
.status-pill.done {
  background: var(--success-soft);
  color: var(--success);
}
@keyframes pillPulse {
  0%, 100% { box-shadow: 0 0 0 0 color-mix(in oklch, var(--warn) 20%, transparent); }
  50%      { box-shadow: 0 0 0 6px color-mix(in oklch, var(--warn) 0%, transparent); }
}

.rx-head {
  display: flex;
  align-items: center;
  gap: var(--gap-md);
  margin-bottom: var(--gap-md);
}
.rx-head-right {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.rx-no {
  font-size: 13px;
  color: var(--muted);
  font-weight: 400;
}
.rx-num {
  font-weight: 700;
  font-size: 16px;
  color: var(--fg);
  font-feature-settings: "tnum";
  letter-spacing: 0.02em;
}
.rx-meta {
  font-size: 13px;
  color: var(--muted);
}

/* ═══ Medications ═══ */
.rx-meds {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: var(--gap-md);
}
.med-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  background: var(--bg);
  border-radius: var(--radius);
  transition: background 0.12s, transform 0.12s;
}
.med-item:hover {
  background: var(--fg-soft);
  transform: translateX(2px);
}
.med-bullet {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--accent);
  flex-shrink: 0;
  opacity: 0.4;
  transition: opacity 0.2s, transform 0.2s;
}
.med-item:hover .med-bullet {
  opacity: 0.8;
  transform: scale(1.6);
}
.med-name {
  font-size: 15px;
  font-weight: 700;
  color: var(--fg);
  white-space: nowrap;
}
.med-detail {
  font-size: 13px;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ═══ Footer ═══ */
.rx-foot {
  display: flex;
  align-items: center;
  gap: var(--gap-md);
  font-size: 12px;
  color: var(--muted);
}
.rx-foot .badge-neutral {
  position: relative;
  overflow: hidden;
}
.rx-foot .badge-neutral::after {
  content: '';
  position: absolute;
  inset: 0;
  background: linear-gradient(90deg, transparent 0%, rgba(255,255,255,0.5) 50%, transparent 100%);
  animation: shimmerBadge 1.2s ease 0.8s 1;
  transform: translateX(-100%);
}
@keyframes shimmerBadge {
  to { transform: translateX(100%); }
}
.rx-remain {
  color: var(--warn);
  font-weight: 600;
  font-size: 13px;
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
.state-error p {
  color: var(--muted);
  font-size: 14px;
}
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
.loading-shell {
  display: flex;
  flex-direction: column;
  gap: var(--gap-lg);
}
.sk-line {
  height: 14px;
  border-radius: 6px;
  background: linear-gradient(90deg, var(--fg-soft) 25%, var(--border) 50%, var(--fg-soft) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.4s ease-in-out infinite;
}
.sk-box {
  height: 100px;
  border-radius: var(--radius-lg);
  background: linear-gradient(90deg, var(--fg-soft) 25%, var(--border) 50%, var(--fg-soft) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.4s ease-in-out infinite;
}
.w-60 { width: 60%; }
.w-40 { width: 40%; }
@keyframes shimmer {
  0% { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}

/* ═══ Responsive ═══ */
@media (prefers-reduced-motion: reduce) {
  .rx-row { animation: none; }
  .status-pill.pending { animation: none; }
  .rx-foot .badge-neutral::after { display: none; }
}

@media (max-width: 640px) {
  .rx-row { padding: var(--gap-md); }
  .rx-head { flex-direction: column; gap: var(--gap-sm); }
  .med-item { flex-direction: column; gap: 2px; }
}
</style>
