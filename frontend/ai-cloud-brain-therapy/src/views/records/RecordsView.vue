<template>
  <section class="section">
    <div class="container">

      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <a href="/">首页</a>
          <span class="sep">/</span>
          <span class="current">挂号记录</span>
        </nav>
        <h1 class="h1">挂号记录</h1>
      </div>

      <!-- Loading -->
      <div v-if="loading" class="loading-shell" v-animate>
        <div class="sk-line w-60"></div>
        <div class="sk-line w-40"></div>
        <div class="sk-box h-80"></div>
        <div class="sk-box h-80"></div>
      </div>

      <!-- Error -->
      <div v-else-if="error" class="state-error" v-animate>
        <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <p>加载挂号记录失败</p>
        <button class="btn btn-primary" @click="retryLoad">重新加载</button>
      </div>

      <template v-else>

        <!-- Tabs -->
        <nav class="tabs" v-animate>
          <button
            v-for="t in tabs"
            :key="t.key"
            class="tab"
            :class="{ active: activeTab === t.key }"
            @click="activeTab = t.key"
          >{{ t.label }}</button>
        </nav>

        <!-- Empty -->
        <div v-if="filteredRecords.length === 0" class="state-empty" v-animate>
          <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="var(--border)" stroke-width="1.5">
            <rect x="3" y="4" width="18" height="18" rx="2"/><path d="M3 10h18"/>
          </svg>
          <p>暂无挂号记录</p>
        </div>

        <!-- Record list -->
        <div v-else class="rec-list" v-animate>
          <div v-for="rec in filteredRecords" :key="rec.id" class="rec-row" :class="rec.status" @click="goDetail(rec)">
            <span class="status-pill" :class="rec.status">
              <span class="pill-dot" :class="rec.status"></span>
              {{ rec.statusLabel }}
            </span>
            <div class="rec-main">
              <span class="rec-dept">{{ rec.dept }}</span>
              <span class="rec-doctor">{{ rec.doctor }}</span>
            </div>
            <span class="rec-time">{{ rec.month }}/{{ rec.day }} {{ rec.time }}</span>
            <button
              v-if="rec.status === 'pending'"
              class="cancel-btn"
              type="button"
              @click.stop="handleCancel(rec)"
            >取消</button>
          </div>
        </div>

      </template>

    </div>
  </section>
</template>

<script setup lang="ts">
// @ts-nocheck
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useRegistration } from '@/composables/useRegistration'
import type { RegistrationInfo } from '@/types'

const { getRegistrationList, cancelRegistration: cancelReg } = useRegistration()
const router = useRouter()
const loading = ref(true)
const error = ref(false)
const activeTab = ref('all')

const tabs = [
  { key: 'all', label: '全部' },
  { key: 'pending', label: '待就诊' },
  { key: 'active', label: '就诊中' },
  { key: 'done', label: '已完成' },
  { key: 'cancelled', label: '已取消' },
]

const records = ref([])

const filteredRecords = computed(() => {
  if (activeTab.value === 'all') return records.value
  return records.value.filter(r => r.status === activeTab.value)
})

function goDetail(rec) {
  router.push(`/registration/detail?registrationId=${rec.id}`)
}

function mapStatus(status) {
  if (status === 'PENDING') return 'pending'
  if (status === 'CHECKED_IN') return 'active'
  if (status === 'IN_PROGRESS') return 'active'
  if (status === 'COMPLETED') return 'done'
  if (status === 'CANCELLED') return 'cancelled'
  if (status === 'NO_SHOW') return 'cancelled'
  if (status === 'SKIPPED') return 'cancelled'
  return 'pending'
}

function mapRecord(item: RegistrationInfo) {
  const [year, month, day] = String(item.visitDate || '').split('-')
  return {
    id: item.registrationId,
    dept: item.departmentName,
    doctor: item.doctorName,
    day: day || '--',
    month: month || '--',
    time: item.visitTime,
    status: mapStatus(item.status),
    statusLabel: item.statusText || item.status,
  }
}

async function loadRecords() {
  const list = await getRegistrationList()
  records.value = list.map(mapRecord)
}

async function handleCancel(rec) {
  try {
    await cancelReg(rec.id)
    await loadRecords()
  } catch (err) {
    alert(err.message || '取消挂号失败')
  }
}

async function retryLoad() {
  error.value = false
  loading.value = true
  try {
    await loadRecords()
    loading.value = false
  } catch (err) {
    loading.value = false
    error.value = true
  }
}

onMounted(async () => {
  try {
    await loadRecords()
    loading.value = false
  } catch (err) {
    loading.value = false
    error.value = true
  }
})
</script>

<style scoped>
/* ═══ Tabs — bolder active ═══ */
.tabs {
  display: flex;
  gap: 0;
  margin-bottom: var(--gap-lg);
  border-bottom: 1px solid var(--border);
}
.tab {
  padding: 10px 20px;
  font-size: 14px;
  color: var(--muted);
  border: none;
  border-bottom: 3px solid transparent;
  background: transparent;
  cursor: pointer;
  transition: color 0.15s, border-color 0.15s;
  font-family: inherit;
  letter-spacing: 0.02em;
}
.tab:hover { color: var(--fg); }
.tab.active { color: var(--accent); border-bottom-color: var(--accent); font-weight: 700; }

/* ═══ Record list — bolder ═══ */
.rec-list {
  display: flex;
  flex-direction: column;
}
.rec-row {
  display: flex;
  align-items: center;
  gap: var(--gap-md);
  padding: 16px 12px;
  border-bottom: 1px solid var(--border);
  cursor: pointer;
  transition: background 0.15s, transform 0.15s;
  border-radius: var(--radius);
  margin: 0 calc(-1 * 12px);
}
.rec-row:hover {
  background: var(--fg-soft);
  transform: translateX(4px);
}
.rec-row:active {
  transform: translateX(4px) scale(0.99);
}
.rec-row:last-child { border-bottom-color: transparent; }

/* Pending rows get subtle accent tint */
.rec-row.pending {
  background: var(--accent-light);
}
.rec-row.pending + .rec-row {
  /* ensures the preceding border stays visible */
}

/* ═══ Status pill ═══ */
.status-pill {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 12px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
  letter-spacing: 0.03em;
  flex-shrink: 0;
}
.status-pill.pending {
  background: var(--accent-soft);
  color: var(--accent);
}
.status-pill.done {
  background: var(--success-soft);
  color: var(--success);
}
.status-pill.active {
  background: var(--accent-soft);
  color: var(--accent);
}
.status-pill.cancelled {
  background: var(--fg-soft);
  color: var(--muted);
}

.pill-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex-shrink: 0;
}
.pill-dot.pending { background: var(--accent); }
.pill-dot.active { background: var(--accent); }
.pill-dot.done { background: var(--success); }
.pill-dot.cancelled { background: var(--muted); }

.rec-main {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: baseline;
  gap: 10px;
}
.rec-dept {
  font-weight: 700;
  font-size: 16px;
  color: var(--fg);
  white-space: nowrap;
}
.rec-doctor {
  font-size: 13px;
  font-weight: 400;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.rec-time {
  font-size: 13px;
  color: var(--muted);
  white-space: nowrap;
  font-feature-settings: "tnum";
  flex-shrink: 0;
}

.cancel-btn {
  padding: 5px 12px;
  border-radius: 999px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--muted);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
  flex-shrink: 0;
}
.cancel-btn:hover {
  border-color: var(--danger);
  color: var(--danger);
}

/* ═══ State ═══ */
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
  height: 56px;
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
  .tabs {
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
    gap: 0;
  }
  .tabs::-webkit-scrollbar { display: none; }
  .tab {
    flex-shrink: 0;
    padding: 10px 16px;
    font-size: 13px;
  }
  .rec-row {
    flex-wrap: wrap;
    gap: var(--gap-sm);
    padding: 12px 8px;
    margin: 0 calc(-1 * 8px);
  }
  .rec-row:hover {
    transform: none;
  }
  .rec-time { width: 100%; margin-left: 0; }
  .rec-main { flex-wrap: wrap; gap: 4px; }
}

@media (max-width: 400px) {
  .tab { padding: 10px 14px; font-size: 13px; }
  .rec-dept { font-size: 14px; }
}
</style>
