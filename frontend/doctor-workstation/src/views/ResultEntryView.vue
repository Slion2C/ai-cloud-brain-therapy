<template>
  <div>
    <div class="content-header fade-in">
      <h2>{{ isLabMode ? '检验结果录入' : '检查结果录入' }}</h2>
      <p>{{ isLabMode ? '录入检验结果并完成检验申请' : '录入检查结果并完成检查申请' }}</p>
    </div>

    <div class="section-card">
      <!-- 搜索栏 -->
      <div class="search-bar">
        <div class="search-input-wrap">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16" class="search-icon"><circle cx="9" cy="9" r="5"/><path d="M13 13l4 4"/></svg>
          <input v-model="keyword" type="text" class="search-input" placeholder="搜索患者姓名 / 项目名称…" @input="onSearchInput" />
        </div>
      </div>

      <!-- 状态筛选 -->
      <div class="filter-bar">
        <div class="filter-tabs">
          <button v-for="tab in tabs" :key="tab.key" class="filter-tab"
            :class="{ active: activeTab === tab.key }"
            @click="switchTab(tab.key)">
            {{ tab.label }}
            <span v-if="tab.count !== undefined" class="tab-count">{{ tab.count }}</span>
          </button>
        </div>
        <span class="order-count">共 {{ filteredOrders.length }} 项</span>
      </div>

      <!-- 加载状态 -->
      <div v-if="loading" class="state-box">
        <div class="spinner" aria-label="加载中…"></div>
        <p>正在加载申请列表…</p>
      </div>

      <!-- 空状态 -->
      <div v-else-if="filteredOrders.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5">
          <circle cx="12" cy="12" r="9"/>
          <path d="M12 8v4M12 16h.01"/>
        </svg>
        <h3>{{ emptyTitle }}</h3>
        <p>{{ emptyDesc }}</p>
      </div>

      <!-- 表格 -->
      <div v-else class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>患者</th>
              <th>项目</th>
              <th>编号</th>
              <th>科室</th>
              <th>临床诊断</th>
              <th>状态</th>
              <th>开单时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="o in filteredOrders" :key="o.orderId" class="fade-in">
              <td>
                <div class="patient-cell">
                  <span class="patient-avatar">{{ (o.patientName || '?')[0] }}</span>
                  <strong>{{ o.patientName }}</strong>
                </div>
              </td>
              <td>
                <span class="item-name">{{ o.examItemName || o.labItemName || o.category }}</span>
              </td>
              <td><code class="order-no">{{ o.orderNo || '—' }}</code></td>
              <td><span class="dept-name">{{ o.departmentName || '—' }}</span></td>
              <td class="diagnosis-cell" :title="o.clinicalDiagnosis">{{ o.clinicalDiagnosis || '—' }}</td>
              <td>
                <span class="status-tag" :class="statusClass(o.status)">{{ statusLabel(o.status) }}</span>
              </td>
              <td class="time-cell">{{ formatTime(o.createdAt) }}</td>
              <td>
                <button v-if="o.status === 'PENDING'" class="btn btn-sm btn-primary" @click="handleStart(o)">
                  开始{{ isLabMode ? '检验' : '检查' }}
                </button>
                <router-link v-else-if="o.status === 'PROCESSING'"
                  :to="'/orders/' + o.orderId + '/result'" class="btn btn-sm btn-outline">
                  继续录入
                </router-link>
                <router-link v-else-if="o.status === 'COMPLETED'"
                  :to="'/orders/' + o.orderId + '/result'" class="btn btn-sm btn-ghost">
                  查看详情
                </router-link>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import { getDoctorInfo } from '@/api/client'
import type { ExamDoctorOrder, LabDoctorOrder } from '@/types'

const {
  fetchExamDoctorOrders, fetchLabDoctorOrders,
  startExamOrder, startLabOrder,
} = useDoctorOrder()

// ── 根据角色自动判断是检查还是检验 ──
const doctorInfo = getDoctorInfo()
const isLabMode = computed(() => doctorInfo?.roleId === 'lab')

const orders = ref<(ExamDoctorOrder | LabDoctorOrder)[]>([])
const loading = ref(false)
const keyword = ref('')
const activeTab = ref('PENDING')

const tabs = computed(() => {
  const counts = countByStatus(orders.value)
  return [
    { key: 'PENDING',    label: '待检查',  count: counts.PENDING },
    { key: 'PROCESSING', label: '检查中',   count: counts.PROCESSING },
    { key: 'COMPLETED',  label: '已完成',   count: counts.COMPLETED },
    { key: 'ALL',        label: '全部',     count: undefined },
  ]
})

const filteredOrders = computed(() => {
  let list = orders.value
  if (activeTab.value !== 'ALL') {
    list = list.filter(o => o.status === activeTab.value)
  }
  if (keyword.value.trim()) {
    const kw = keyword.value.trim().toLowerCase()
    list = list.filter(o =>
      (o.patientName || '').toLowerCase().includes(kw) ||
      ((o as ExamDoctorOrder).examItemName || (o as LabDoctorOrder).labItemName || '').toLowerCase().includes(kw) ||
      (o.orderNo || '').toLowerCase().includes(kw)
    )
  }
  return list
})

const emptyTitle = computed(() => {
  if (keyword.value.trim()) return '未找到匹配的申请'
  const map: Record<string, string> = {
    PENDING: '暂无待检查项目',
    PROCESSING: '暂无检查中的项目',
    COMPLETED: '暂无已完成的记录',
    ALL: '暂无申请记录',
  }
  return map[activeTab.value] || '暂无数据'
})

const emptyDesc = computed(() => {
  if (keyword.value.trim()) return '请尝试其他关键词搜索'
  const map: Record<string, string> = {
    PENDING: isLabMode.value ? '当前没有待处理的检验申请' : '当前没有待处理的检查申请',
    PROCESSING: isLabMode.value ? '没有正在进行的检验' : '没有正在进行的检查',
    COMPLETED: '所有已完成的记录将显示在这里',
    ALL: isLabMode.value ? '尚未有检验申请记录' : '尚未有检查申请记录',
  }
  return map[activeTab.value] || ''
})

function countByStatus(list: (ExamDoctorOrder | LabDoctorOrder)[]): Record<string, number> {
  return {
    PENDING: list.filter(o => o.status === 'PENDING').length,
    PROCESSING: list.filter(o => o.status === 'PROCESSING').length,
    COMPLETED: list.filter(o => o.status === 'COMPLETED').length,
  }
}

function statusClass(s: string): string {
  const map: Record<string, string> = {
    PENDING: 'wait',
    PROCESSING: 'treating',
    COMPLETED: 'done',
  }
  return map[s] || ''
}

function statusLabel(s: string): string {
  const map: Record<string, string> = {
    PENDING: isLabMode.value ? '待检验' : '待检查',
    PROCESSING: isLabMode.value ? '检验中' : '检查中',
    COMPLETED: '已完成',
  }
  return map[s] || s
}

function formatTime(t: string): string {
  if (!t) return ''
  const d = new Date(t)
  return `${d.getFullYear()}/${d.getMonth() + 1}/${d.getDate()} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

// ── 防抖搜索 ──
let searchTimer: ReturnType<typeof setTimeout> | null = null
function onSearchInput() {
  if (searchTimer) clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    loadOrders()
  }, 300)
}

// ── 切换标签时重新从 API 获取 ──
function switchTab(key: string) {
  activeTab.value = key
  loadOrders()
}

// ── 开始检查/检验 ──
async function handleStart(order: ExamDoctorOrder | LabDoctorOrder) {
  try {
    if (isLabMode.value) {
      await startLabOrder(order.orderId)
    } else {
      await startExamOrder(order.orderId)
    }
    ElMessage.success(isLabMode.value ? '已开始检验' : '已开始检查')
    order.status = 'PROCESSING'
  } catch (e: any) {
    ElMessage.error(e.message || '操作失败')
  }
}

// ── 加载数据 ──
async function loadOrders() {
  loading.value = true
  try {
    const params: { status?: string; keyword?: string } = {}
    if (activeTab.value !== 'ALL') params.status = activeTab.value
    if (keyword.value.trim()) params.keyword = keyword.value.trim()

    if (isLabMode.value) {
      orders.value = await fetchLabDoctorOrders(params)
    } else {
      orders.value = await fetchExamDoctorOrders(params)
    }
  } catch (e) {
    console.error('加载申请失败', e)
    orders.value = []
  } finally {
    loading.value = false
  }
}

onMounted(loadOrders)
</script>

<style scoped>
.search-bar {
  padding: 14px 20px;
  border-bottom: 1px solid var(--border);
}
.search-input-wrap {
  position: relative;
  max-width: 360px;
}
.search-icon {
  position: absolute;
  left: 10px;
  top: 50%;
  transform: translateY(-50%);
  color: var(--muted);
  pointer-events: none;
}
.search-input {
  width: 100%;
  padding: 7px 10px 7px 32px;
  border: 1px solid var(--border);
  border-radius: 8px;
  font: 13px/1.4 var(--font-body);
  background: var(--bg);
  outline: none;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.search-input:focus {
  border-color: var(--accent);
  box-shadow: 0 0 0 3px var(--accent-soft);
}
.search-input::placeholder {
  color: var(--muted);
}

.filter-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 20px;
  border-bottom: 1px solid var(--border);
  flex-wrap: wrap;
}
.filter-tabs {
  display: flex;
  gap: 4px;
}
.filter-tab {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 14px;
  border-radius: 999px;
  font: 500 12px/1 var(--font-body);
  border: 1px solid var(--border);
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  transition: all 0.15s;
}
.filter-tab.active {
  background: var(--accent-soft);
  color: var(--accent);
  border-color: transparent;
}
.filter-tab:hover:not(.active) {
  background: var(--fg-soft);
}
.tab-count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  height: 16px;
  padding: 0 5px;
  border-radius: 8px;
  font: 600 10px/1 var(--font-body);
  background: var(--fg-soft);
  color: var(--muted);
}
.filter-tab.active .tab-count {
  background: var(--accent-light);
  color: var(--accent);
}
.order-count {
  font: 400 12px/1 var(--font-body);
  color: var(--muted);
  margin-left: auto;
  white-space: nowrap;
}

.patient-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.patient-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent);
  display: grid;
  place-items: center;
  font: 600 12px/1 var(--font-display);
  flex-shrink: 0;
}
.item-name {
  font-weight: 500;
  color: var(--fg);
}
.order-no {
  font: 400 11px/1.3 var(--font-mono);
  color: var(--muted);
  background: var(--fg-soft);
  padding: 2px 6px;
  border-radius: 4px;
}
.dept-name {
  font-size: 12px;
  color: var(--muted);
}
.diagnosis-cell {
  max-width: 140px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12px;
  color: var(--muted);
}
.time-cell {
  font: 400 12px/1.3 var(--font-mono);
  color: var(--muted);
  white-space: nowrap;
}
</style>
