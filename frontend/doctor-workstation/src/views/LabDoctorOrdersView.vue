<template>
  <div>
    <div class="content-header fade-in">
      <h2>检验申请处理</h2>
      <p>查看门诊医生开立的真实检验申请，并完成检验结果录入。</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <div class="filter-tabs">
          <button
            v-for="tab in tabs"
            :key="tab.key"
            class="filter-tab"
            :class="{ active: activeTab === tab.key }"
            @click="changeStatus(tab.key)"
          >
            {{ tab.label }}
          </button>
        </div>
        <label for="lab-order-search" class="visually-hidden">搜索检验申请</label>
        <input
          id="lab-order-search"
          v-model.trim="keyword"
          class="search-input"
          type="search"
          placeholder="搜索患者、申请单号或项目"
          @keyup.enter="loadOrders"
        />
        <button class="btn btn-sm" :disabled="loading" @click="loadOrders">查询</button>
        <span class="order-count">共 {{ orders.length }} 项</span>
      </div>

      <div v-if="loading" class="state-box">
        <h3>正在加载检验申请...</h3>
      </div>

      <div v-else-if="error" class="state-box">
        <h3>加载失败</h3>
        <p>{{ error }}</p>
        <button class="btn btn-primary" @click="loadOrders">重试</button>
      </div>

      <div v-else-if="orders.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v4M12 16h.01"/></svg>
        <h3>暂无检验申请</h3>
        <p>当前没有符合条件的检验申请。</p>
      </div>

      <div v-else class="table-wrapper">
        <el-table :data="orders" stripe style="width: 100%">
          <el-table-column label="患者" width="140">
            <template #default="{ row }">
              <strong>{{ row.patientName }}</strong>
              <div class="sub-text">{{ row.gender || '-' }} · {{ row.age || '-' }} 岁</div>
            </template>
          </el-table-column>
          <el-table-column label="检验项目" min-width="180">
            <template #default="{ row }">
              {{ row.itemName }}
              <div class="sub-text">{{ row.orderNo }}</div>
            </template>
          </el-table-column>
          <el-table-column prop="sampleType" label="样本类型" width="100" />
          <el-table-column prop="clinicalDiagnosis" label="临床诊断" width="140" />
          <el-table-column prop="purpose" label="申请目的" width="120" />
          <el-table-column label="开单时间" width="150">
            <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="labStatusTagType(row.status)" size="small" effect="plain">{{ statusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="130" fixed="right">
            <template #default="{ row }">
              <el-button v-if="row.status === 'PENDING'" type="primary" size="small" :disabled="busyId === row.orderId" @click="startOrder(row)">开始检验</el-button>
              <el-button v-else-if="row.status === 'PROCESSING'" type="primary" size="small" @click="$router.push('/lab-result-entry?orderId=' + row.orderId)">录入结果</el-button>
              <el-button v-else size="small" @click="$router.push('/lab-result-entry?orderId=' + row.orderId)">查看</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { onMounted, ref } from 'vue'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
const { fetchLabDoctorOrders, startLabOrder } = useDoctorOrder()

const activeTab = ref('ACTIVE')
const keyword = ref('')
const orders = ref([])
const loading = ref(false)
const error = ref('')
const busyId = ref(null)

const tabs = [
  { key: 'ACTIVE', label: '待处理' },
  { key: 'PENDING', label: '待检验' },
  { key: 'PROCESSING', label: '检验中' },
  { key: 'COMPLETED', label: '已完成' },
  { key: 'ALL', label: '全部' },
]

async function loadOrders() {
  loading.value = true
  error.value = ''
  try {
    orders.value = await fetchLabDoctorOrders({
      status: activeTab.value,
      keyword: keyword.value,
    })
  } catch (err) {
    error.value = err.message || '检验申请加载失败'
  } finally {
    loading.value = false
  }
}

function changeStatus(status) {
  activeTab.value = status
  loadOrders()
}

async function startOrder(order) {
  busyId.value = order.orderId
  error.value = ''
  try {
    await startLabOrder(order.orderId)
    await loadOrders()
  } catch (err) {
    error.value = err.message || '开始检验失败'
  } finally {
    busyId.value = null
  }
}

function statusLabel(status) {
  return {
    PENDING: '待检验',
    PROCESSING: '检验中',
    COMPLETED: '已完成',
    CANCELLED: '已取消',
  }[status] || status || '-'
}

function labStatusTagType(status) {
  if (status === 'PENDING') return 'warning'
  if (status === 'PROCESSING') return 'primary'
  if (status === 'COMPLETED') return 'success'
  return 'info'
}

function formatTime(value) {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  const hour = String(date.getHours()).padStart(2, '0')
  const minute = String(date.getMinutes()).padStart(2, '0')
  return `${month}/${day} ${hour}:${minute}`
}

onMounted(loadOrders)
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.filter-tabs { display: flex; gap: 4px; flex-wrap: wrap; }
.filter-tab { padding: 5px 14px; border-radius: 999px; font: 500 12px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; transition: all 0.15s; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.filter-tab:hover:not(.active) { background: var(--fg-soft); }
.search-input { min-width: 220px; height: 32px; border: 1px solid var(--border); border-radius: 8px; padding: 0 10px; background: var(--surface); }
.order-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.time-cell { font: 400 12px/1.3 var(--font-mono, monospace); color: var(--muted); }
.sub-text { margin-top: 3px; font-size: 12px; color: var(--muted); }
.actions-cell { white-space: nowrap; }
.status-tag.active { background: #e8f3ff; color: #2563eb; }
.status-tag.cancelled { background: #f3f4f6; color: #6b7280; }
</style>
