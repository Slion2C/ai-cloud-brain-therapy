<template>
  <div>
    <div class="content-header fade-in">
      <h2>通知审计</h2>
      <p>查看通知发送记录与状态</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索收件人ID…" clearable style="width:200px" />
        <el-select v-model="receiverTypeFilter" style="width:120px">
          <el-option value="all" label="全部接收方" />
          <el-option value="PATIENT" label="患者" />
          <el-option value="DOCTOR" label="医生" />
          <el-option value="ADMIN" label="管理员" />
        </el-select>
        <el-select v-model="statusFilter" style="width:120px">
          <el-option value="all" label="全部状态" />
          <el-option value="DELIVERED" label="已发送" />
          <el-option value="FAILED" label="失败" />
          <el-option value="PENDING" label="待发送" />
        </el-select>
        <span class="record-count">共 {{ filteredItems.length }} 条记录</span>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredItems" stripe style="width:100%">
          <el-table-column prop="id" label="ID" width="60" />
          <el-table-column label="事件ID" width="100">
            <template #default="{ row }">
              <span style="font-size:12px;">{{ row.eventId || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="messageType" label="消息类型" min-width="120" />
          <el-table-column prop="receiverId" label="收件人ID" min-width="110" />
          <el-table-column label="接收方类型" width="100">
            <template #default="{ row }">
              {{ receiverTypeLabels[row.receiverType] || row.receiverType || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="statusType[row.deliveryStatus]" size="small">{{ statusLabels[row.deliveryStatus] }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createdAt" label="创建时间" width="160" />
          <el-table-column prop="deliveredAt" label="实际投递时间" width="160">
            <template #default="{ row }">{{ row.deliveredAt || '-' }}</template>
          </el-table-column>
          <el-table-column prop="retryCount" label="重试次数" width="90" />
          <el-table-column label="错误信息" min-width="180">
            <template #default="{ row }">
              <span v-if="row.lastError" style="color:var(--el-color-danger);font-size:12px;">{{ row.lastError }}</span>
              <span v-else-if="row.deliveryStatus === 'PENDING'" style="color:var(--el-color-warning);font-size:12px;">等待通知通道确认</span>
              <span v-else style="color:var(--el-text-color-secondary);font-size:12px;">-</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useNotificationAudit } from '@/composables/useNotification'

const receiverTypeLabels: Record<string, string> = {
  PATIENT: '患者',
  DOCTOR: '医生',
  ADMIN: '管理员',
}

const statusLabels: Record<string, string> = {
  DELIVERED: '已发送',
  FAILED: '失败',
  PENDING: '待发送',
}

const statusType: Record<string, string> = {
  DELIVERED: 'success',
  FAILED: 'danger',
  PENDING: 'warning',
}

const searchQuery = ref('')
const receiverTypeFilter = ref('all')
const statusFilter = ref('all')
const { items, fetch } = useNotificationAudit()
onMounted(() => fetch())

const filteredItems = computed(() => {
  return items.value.filter(item => {
    if (searchQuery.value && !String(item.receiverId).includes(searchQuery.value)) return false
    if (receiverTypeFilter.value !== 'all' && item.receiverType !== receiverTypeFilter.value) return false
    if (statusFilter.value !== 'all' && item.deliveryStatus !== statusFilter.value) return false
    return true
  })
})
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
