<template>
  <div>
    <!-- 筛选 -->
    <div class="section-card">
      <div class="filter-bar">
        <div class="search-wrap">
          <svg class="search-icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14" aria-hidden="true"><circle cx="7" cy="7" r="5"/><path d="M11 11l3.5 3.5"/></svg>
          <label for="queue-search" class="visually-hidden">搜索患者</label>
          <input id="queue-search" type="text" class="search-input" v-model="searchQuery" placeholder="姓名或主诉…" />
        </div>
        <select v-model="riskFilter" class="risk-select" aria-label="风险筛选">
          <option value="all">全部风险</option>
          <option value="high">高风险</option>
          <option value="mid">中风险</option>
          <option value="low">低风险</option>
        </select>
        <select v-model="statusFilter" class="risk-select" aria-label="状态筛选">
          <option value="all">全部状态</option>
          <option value="wait">待诊</option>
          <option value="treating">就诊中</option>
          <option value="done">已完成</option>
        </select>
        <span class="queue-count">共 {{ filteredPatients.length }} 位</span>
      </div>
    </div>

    <!-- Loading / Empty -->
    <div v-if="loading" class="state-box">
      <div class="spinner"></div>
      <h3>加载中…</h3>
      <p>正在获取今日挂号患者列表</p>
    </div>
    <div v-else-if="filteredPatients.length === 0" class="state-box">
      <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><rect x="3" y="3" width="18" height="18" rx="2"/><path d="M3 9h18"/><path d="M9 21V9"/></svg>
      <h3>{{ hasActiveFilters ? '暂无匹配患者' : '暂无患者' }}</h3>
      <p>{{ hasActiveFilters ? '尝试调整筛选条件' : '今日暂无候诊患者' }}</p>
      <button v-if="hasActiveFilters" class="btn btn-primary" @click="resetFilters">重置筛选</button>
    </div>

    <!-- 卡片式行列表 -->
    <div v-else>
      <div class="queue-header">
        <span class="qh-date">今日 · 门诊患者列表</span>
        <span class="qh-count">{{ filteredPatients.length }} 位候诊</span>
      </div>
      <div ref="listRef" class="queue-cards" role="list" aria-label="候诊患者列表" @keydown="onListKeydown">
      <router-link
        v-for="(p, idx) in sortedPatients"
        :key="p.registrationId"
        :to="'/patient-detail?registrationId=' + p.registrationId"
        class="queue-card"
        :class="[riskClass(p.riskLevel), statusClass(p.status), { focused: focusedIndex === idx }]"
        role="listitem"
        :tabindex="focusedIndex === idx ? 0 : -1"
        @focus="focusedIndex = idx"
      >
        <div class="qc-avatar" :class="riskClass(p.riskLevel)">{{ p.patientName[0] }}</div>
        <div class="qc-main">
          <div class="qc-line1">
            <strong class="qc-name">{{ p.patientName }}</strong>
            <span class="qc-no">{{ p.queueNo }} 号</span>
            <span class="qc-risk-tag" :class="riskClass(p.riskLevel)">{{ p.riskLevel }}</span>
          </div>
          <div class="qc-line2">{{ p.chiefComplaint }}</div>
          <div class="qc-line3">
            <span>{{ p.gender }} · {{ p.age }} 岁</span>
            <span class="qc-status" :class="statusClass(p.status)">{{ statusText(p.status) }}</span>
          </div>
        </div>
        <div class="qc-arrow" aria-hidden="true">
          <svg viewBox="0 0 12 12" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><path d="M4 2l4 4-4 4"/></svg>
        </div>
      </router-link>
    </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, watch, nextTick } from 'vue'
import { fetchDoctorPatientQueue } from '@/api/client'
import type { QueuePatient } from '@/types'

const loading = ref(true)
const patients = ref<QueuePatient[]>([])
const searchQuery = ref('')
const riskFilter = ref('all')
const statusFilter = ref('all')
const focusedIndex = ref(-1)
const listRef = ref<HTMLElement | null>(null)
const hasActiveFilters = computed(() => Boolean(searchQuery.value.trim()) || riskFilter.value !== 'all' || statusFilter.value !== 'all')

function onListKeydown(e: KeyboardEvent) {
  const max = filteredPatients.value.length - 1
  if (e.key === 'ArrowDown') { e.preventDefault(); focusedIndex.value = Math.min(focusedIndex.value + 1, max) }
  if (e.key === 'ArrowUp') { e.preventDefault(); focusedIndex.value = Math.max(focusedIndex.value - 1, 0) }
}

const filteredPatients = computed(() =>
  patients.value.filter(p => {
    if (searchQuery.value && !p.patientName.includes(searchQuery.value) && !p.chiefComplaint.includes(searchQuery.value)) return false
    if (riskFilter.value !== 'all') {
      const riskMap: Record<string, string> = { '高风险': 'high', '中风险': 'mid', '低风险': 'low' }
      if (riskMap[p.riskLevel] !== riskFilter.value) return false
    }
    if (statusFilter.value !== 'all') {
      const statusMap: Record<string, string> = { 'PENDING': 'wait', 'CHECKED_IN': 'wait', 'IN_PROGRESS': 'treating', 'COMPLETED': 'done', 'NO_SHOW': 'closed', 'SKIPPED': 'closed' }
      if (statusMap[p.status] !== statusFilter.value) return false
    }
    return true
  })
)

const sortedPatients = computed(() => {
  const riskWeight: Record<string, number> = { '高风险': 3, '中风险': 2, '低风险': 1 }
  return [...filteredPatients.value].sort((a, b) =>
    (riskWeight[b.riskLevel] || 0) - (riskWeight[a.riskLevel] || 0) || (a.queueNo || '').localeCompare(b.queueNo || '')
  )
})

function riskText(r: string) { return r }
function statusText(s: string) { return { 'PENDING': '待签到', 'CHECKED_IN': '已签到', 'IN_PROGRESS': '就诊中', 'COMPLETED': '已完成', 'NO_SHOW': '爽约', 'SKIPPED': '已跳过', 'CANCELLED': '已取消' }[s] || s }
function riskClass(r: string): string {
  if (r === '高风险') return 'risk-high'
  if (r === '中风险') return 'risk-mid'
  return 'risk-low'
}
function statusClass(s: string): string {
  if (s === 'PENDING' || s === 'CHECKED_IN') return 'status-wait'
  if (s === 'IN_PROGRESS') return 'status-treating'
  if (s === 'COMPLETED') return 'status-done'
  if (s === 'NO_SHOW' || s === 'SKIPPED' || s === 'CANCELLED') return 'status-closed'
  return ''
}
function resetFilters() { searchQuery.value = ''; riskFilter.value = 'all'; statusFilter.value = 'all' }

onMounted(async () => {
  try {
    patients.value = await fetchDoctorPatientQueue()
  } catch {
    patients.value = []
  }
  loading.value = false
})

watch(focusedIndex, async (idx) => {
  await nextTick()
  if (idx >= 0 && listRef.value) {
    const cards = listRef.value.querySelectorAll<HTMLElement>('.queue-card')
    cards[idx]?.focus()
  }
})
</script>

<style scoped>
/* 筛选 */
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; flex-wrap: wrap; }
.search-wrap { position: relative; flex: 1; min-width: 180px; }
.search-icon { position: absolute; left: 12px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.search-input { width: 100%; padding: 8px 12px 8px 34px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.4 var(--font-body); outline: none; background: var(--bg); }
.search-input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.risk-select { padding: 7px 28px 7px 10px; border: 1px solid var(--border); border-radius: 6px; font: 500 12px/1.3 var(--font-body); color: var(--fg); background: var(--surface); cursor: pointer; outline: none; appearance: none; -webkit-appearance: none; background-image: url("data:image/svg+xml,%3Csvg viewBox='0 0 14 14' xmlns='http://www.w3.org/2000/svg' fill='none' stroke='%236b7c7a' stroke-width='1.5'%3E%3Cpath d='M3 5l4 4 4-4'/%3E%3C/svg%3E"); background-repeat: no-repeat; background-position: right 6px center; background-size: 14px 14px; }
.risk-select:focus { border-color: var(--accent); }
.queue-count { font: 400 12px/1 var(--font-mono); color: var(--muted); margin-left: auto; white-space: nowrap; }

/* 页面标题 */
.queue-header { display: flex; justify-content: space-between; align-items: baseline; padding: 0 0 10px; }
.qh-date { font: 500 12px/1 var(--font-mono); color: var(--muted); }
.qh-count { font: 400 12px/1 var(--font-mono); color: var(--muted); }

/* 卡片列表 */
.queue-cards { display: flex; flex-direction: column; gap: 8px; }
.queue-card { display: flex; align-items: center; gap: 14px; padding: 16px 20px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); text-decoration: none; color: var(--fg); transition: border-color 0.15s, background 0.15s; }
.queue-card:hover { border-color: var(--accent); background: var(--accent-bg); }
.queue-card.focused { border-color: var(--accent); box-shadow: 0 0 0 2px var(--accent-soft); outline: none; }
.queue-card.risk-high { border-left: 4px solid var(--danger); }
.queue-card.risk-mid { border-left: 4px solid var(--warning); }
.queue-card.risk-low { border-left: 4px solid transparent; }
.queue-card.status-done { opacity: 0.55; }
.queue-card.status-closed { opacity: 0.5; filter: grayscale(0.2); }

.qc-avatar { width: 44px; height: 44px; border-radius: 50%; display: grid; place-items: center; font: 700 16px/1 var(--font-display); flex-shrink: 0; }
.qc-avatar.risk-high { background: var(--danger-soft); color: var(--danger); }
.qc-avatar.risk-mid { background: var(--warning-soft); color: var(--warning); }
.qc-avatar.risk-low { background: var(--accent-soft); color: var(--accent); }

.qc-main { flex: 1; min-width: 0; }
.qc-line1 { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.qc-name { font: 600 15px/1.3 var(--font-display); }
.qc-no { font: 400 12px/1 var(--font-mono); color: var(--muted); }
.qc-risk-tag { font: 500 10px/1 var(--font-mono); padding: 2px 7px; border-radius: 999px; }
.qc-risk-tag.risk-high { background: var(--danger-soft); color: var(--danger); }
.qc-risk-tag.risk-mid { background: var(--warning-soft); color: var(--warning); }
.qc-risk-tag.risk-low { display: none; }

.qc-line2 { font: 400 13px/1.5 var(--font-body); color: var(--fg); margin-top: 4px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.qc-line3 { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-top: 6px; font: 400 11px/1.3 var(--font-body); color: var(--muted); }
.qc-allergy { color: var(--danger); font-weight: 500; padding: 1px 6px; background: var(--danger-soft); border-radius: 3px; }
.qc-status { padding: 2px 7px; border-radius: 999px; font: 500 10px/1 var(--font-mono); }
.qc-status.wait { background: var(--warning-soft); color: var(--warning); }
.qc-status.treating { background: var(--info-soft); color: var(--info); }
.qc-status.done { background: var(--success-soft); color: var(--success); }

.qc-arrow { color: var(--muted); flex-shrink: 0; opacity: 0; transition: opacity 0.15s, transform 0.15s; }
.queue-card:hover .qc-arrow { opacity: 1; transform: translateX(2px); }

/* 共享 */
.state-box { display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 60px 20px; gap: 8px; text-align: center; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); }
.state-box h3 { font: 600 14px/1.3 var(--font-body); margin: 0; }
.state-box p { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin: 0; }
.visually-hidden { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0,0,0,0); border: 0; }
</style>
