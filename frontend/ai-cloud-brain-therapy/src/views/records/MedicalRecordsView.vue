<template>
  <section class="section">
    <div class="container">

      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <a href="/">首页</a>
          <span class="sep">/</span>
          <span class="current">电子病历</span>
        </nav>
        <h1 class="h1">电子病历</h1>
        <p class="lead">查看您的历次就诊病历记录。</p>
      </div>

      <!-- Loading -->
      <div v-if="loading" class="loading-shell" v-animate>
        <div class="sk-line w-60"></div>
        <div class="sk-line w-40"></div>
        <div class="sk-box h-90"></div>
        <div class="sk-box h-90"></div>
      </div>

      <!-- Error -->
      <div v-else-if="error" class="state-error" v-animate>
        <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <p>加载病历记录失败，请重试</p>
        <button class="btn btn-primary" @click="retryLoad">重新加载</button>
      </div>

      <!-- Empty -->
      <div v-else-if="records.length === 0" class="state-empty" v-animate>
        <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="var(--border)" stroke-width="1.5">
          <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><polyline points="14 2 14 8 20 8"/>
        </svg>
        <p>暂无病历记录</p>
      </div>

      <!-- Record list -->
      <div v-else class="rec-list" v-animate>
        <div v-for="rec in records" :key="rec.id" class="rec-row" @click="openRecord(rec)">
          <div class="rec-head">
            <span class="rec-dept">{{ rec.dept }}</span>
            <span class="rec-doctor">{{ rec.doctor }}</span>
            <span class="rec-date">{{ formatDate(rec.date) }}</span>
          </div>
          <div class="rec-details">
            <div class="rd"><span class="rd-label">主诉</span><span>{{ rec.chiefComplaint }}</span></div>
            <div class="rd"><span class="rd-label">诊断</span><span>{{ rec.diagnosis }}</span></div>
            <div class="rd"><span class="rd-label">治疗</span><span class="rd-text">{{ rec.treatment }}</span></div>
          </div>
          <div class="rec-badges">
            <span class="badge badge-success">已确认</span>
            <span v-if="rec.aiGenerated" class="badge badge-accent">AI 辅助</span>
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

const records = ref([
  { id: 1, dept: '呼吸内科', doctor: '李敏 副主任医师', date: '2026-06-16', chiefComplaint: '咳嗽、咳痰伴发热 3 天', diagnosis: '急性上呼吸道感染', treatment: '口服抗生素，对症支持治疗，随诊', aiGenerated: true },
  { id: 2, dept: '消化内科', doctor: '陈建国 主任医师', date: '2026-06-10', chiefComplaint: '上腹部隐痛 1 周', diagnosis: '慢性胃炎', treatment: '口服抑酸药物，注意饮食，定期复查', aiGenerated: true },
  { id: 3, dept: '心血管内科', doctor: '赵强 主治医师', date: '2026-06-03', chiefComplaint: '头晕、心悸 2 天', diagnosis: '高血压 1 级', treatment: '口服降压药物，低盐饮食，监测血压', aiGenerated: false },
])

function formatDate(iso) {
  const [y, m, d] = iso.split('-')
  return `${y}/${m}/${d}`
}

function openRecord(rec) {
  // Future: navigate to detail
}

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
  }, 500)
})
</script>

<style scoped>
/* ═══ Record list ═══ */
.rec-list {
  display: flex;
  flex-direction: column;
}
.rec-row {
  padding: 18px 14px;
  border-bottom: 1px solid var(--border);
  cursor: pointer;
  transition: background 0.12s;
  border-radius: var(--radius);
  margin: 0 calc(-1 * 14px);
}
.rec-row:hover {
  background: var(--fg-soft);
}
.rec-row:last-child {
  border-bottom-color: transparent;
}

.rec-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 10px;
}
.rec-dept {
  font-weight: 600;
  font-size: 15px;
  color: var(--fg);
  white-space: nowrap;
}
.rec-doctor {
  font-size: 13px;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.rec-date {
  margin-left: auto;
  font-size: 12px;
  color: var(--muted);
  white-space: nowrap;
  font-feature-settings: "tnum";
}

.rec-details {
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin-bottom: 10px;
}
.rd {
  display: flex;
  gap: 8px;
  font-size: 14px;
  line-height: 1.5;
}
.rd-label {
  color: var(--muted);
  flex-shrink: 0;
  font-weight: 500;
  min-width: 40px;
}
.rd-text {
  overflow: hidden;
  text-overflow: ellipsis;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.rec-badges {
  display: flex;
  gap: 6px;
}

/* ═══ States ═══ */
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
  height: 90px;
  border-radius: var(--radius);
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
@media (max-width: 640px) {
  .rec-row { padding: 14px 0; margin: 0; }
  .rec-head { flex-wrap: wrap; gap: 4px 8px; }
  .rec-date { margin-left: 0; width: 100%; }
  .rd { flex-direction: column; gap: 0; }
  .rd-label { min-width: auto; }
}
</style>
