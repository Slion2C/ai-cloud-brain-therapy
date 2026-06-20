<template>
  <div>
    <div class="content-header fade-in">
      <h2>检查申请处理</h2>
      <p>查看门诊医生开立的检查申请，开始检查并录入结果。</p>
    </div>

    <div v-if="error" class="alert alert-danger mb-md" role="alert">
      <span>!</span><span>{{ error }}</span>
    </div>
    <div v-if="success" class="alert alert-info mb-md" role="status">
      <span>i</span><span>{{ success }}</span>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="filter-tabs">
          <button
            v-for="tab in tabs"
            :key="tab.key"
            class="filter-tab"
            :class="{ active: activeTab === tab.key }"
            @click="changeTab(tab.key)"
          >
            {{ tab.label }}
          </button>
        </div>
        <input
          v-model.trim="keyword"
          class="search-input"
          placeholder="搜索患者、申请单号、检查项目..."
          @keyup.enter="loadOrders"
        />
        <button class="btn btn-sm btn-secondary" :disabled="loading" @click="loadOrders">查询</button>
        <span class="order-count">共 {{ orders.length }} 项</span>
      </div>

      <div v-if="loading" class="state-box">
        <span class="spinner" aria-hidden="true"></span>
        <h3>正在加载检查申请...</h3>
      </div>

      <div v-else-if="orders.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v4M12 16h.01"/></svg>
        <h3>暂无检查申请</h3>
        <p>当前没有符合条件的检查申请。</p>
      </div>

      <div v-else class="table-wrapper">
        <table>
          <thead>
            <tr>
              <th>患者</th>
              <th>检查项目</th>
              <th>申请科室</th>
              <th>临床诊断</th>
              <th>申请目的</th>
              <th>状态</th>
              <th>开单时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="order in orders" :key="order.orderId">
              <td>
                <strong>{{ order.patientName }}</strong>
                <div class="subtle">申请单 {{ order.orderNo }}</div>
              </td>
              <td>{{ order.itemName }}</td>
              <td>{{ order.category || '-' }}</td>
              <td>{{ order.clinicalDiagnosis || '-' }}</td>
              <td class="purpose-cell">{{ order.purpose || '-' }}</td>
              <td><span class="status-tag" :class="statusClass(order.status)">{{ statusLabel(order.status) }}</span></td>
              <td class="time-cell">{{ formatTime(order.createdAt) }}</td>
              <td class="action-cell">
                <button
                  v-if="order.status === 'PENDING'"
                  class="btn btn-sm btn-primary"
                  :disabled="submittingId === order.orderId"
                  @click="startOrder(order)"
                >
                  {{ submittingId === order.orderId ? '处理中...' : '开始检查' }}
                </button>
                <router-link
                  v-else-if="order.status === 'PROCESSING'"
                  class="btn btn-sm btn-primary"
                  :to="`/result-entry?orderId=${order.orderId}`"
                >
                  录入结果
                </router-link>
                <router-link
                  v-else
                  class="btn btn-sm btn-secondary"
                  :to="`/result-entry?orderId=${order.orderId}`"
                >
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

<script setup>
import { onMounted, ref } from 'vue'
import { fetchExamDoctorOrders, startExamOrder } from '@/api/client'

const loading = ref(false)
const error = ref('')
const success = ref('')
const activeTab = ref('ACTIVE')
const keyword = ref('')
const orders = ref([])
const submittingId = ref(null)

const tabs = [
  { key: 'ACTIVE', label: '待处理' },
  { key: 'PENDING', label: '待开始' },
  { key: 'PROCESSING', label: '检查中' },
  { key: 'COMPLETED', label: '已完成' },
  { key: 'ALL', label: '全部' },
]

function changeTab(tab) {
  activeTab.value = tab
  loadOrders()
}

async function loadOrders() {
  loading.value = true
  error.value = ''
  try {
    orders.value = await fetchExamDoctorOrders({
      status: activeTab.value,
      keyword: keyword.value,
    })
  } catch (err) {
    error.value = err.message || '检查申请加载失败'
  } finally {
    loading.value = false
  }
}

async function startOrder(order) {
  submittingId.value = order.orderId
  error.value = ''
  success.value = ''
  try {
    await startExamOrder(order.orderId)
    success.value = `已开始检查：${order.patientName} - ${order.itemName}`
    await loadOrders()
  } catch (err) {
    error.value = err.message || '开始检查失败'
  } finally {
    submittingId.value = null
  }
}

function statusLabel(status) {
  return {
    PENDING: '待开始',
    PROCESSING: '检查中',
    COMPLETED: '已完成',
    CANCELLED: '已取消',
  }[status] || status || '-'
}

function statusClass(status) {
  return {
    PENDING: 'wait',
    PROCESSING: 'doing',
    COMPLETED: 'done',
    CANCELLED: 'cancelled',
  }[status] || 'wait'
}

function formatTime(value) {
  if (!value) return '-'
  const d = new Date(value)
  return `${d.getMonth() + 1}/${d.getDate()} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

onMounted(loadOrders)
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.filter-tabs { display: flex; gap: 4px; flex-wrap: wrap; }
.filter-tab { padding: 5px 14px; border-radius: 999px; font: 500 12px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; transition: all 0.15s; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.search-input { min-width: 240px; flex: 1; max-width: 360px; }
.order-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.time-cell { font: 400 12px/1.3 var(--font-mono, monospace); color: var(--muted); white-space: nowrap; }
.purpose-cell { max-width: 220px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.subtle { margin-top: 4px; color: var(--muted); font: 400 12px/1.3 var(--font-body); }
.action-cell { white-space: nowrap; }
.status-tag.doing { background: #dbeafe; color: #1d4ed8; }
.status-tag.cancelled { background: #f3f4f6; color: #6b7280; }
</style>
