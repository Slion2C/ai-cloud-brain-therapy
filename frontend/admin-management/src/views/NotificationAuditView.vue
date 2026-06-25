<template>
  <div>
    <div class="content-header fade-in">
      <h2>通知审计</h2>
      <p>查看通知发送记录与状态</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索收件人…" clearable style="width:200px" />
        <el-select v-model="channelFilter" style="width:120px">
          <el-option value="all" label="全部渠道" />
          <el-option value="sms" label="短信" />
          <el-option value="app" label="App推送" />
          <el-option value="email" label="邮件" />
        </el-select>
        <el-select v-model="statusFilter" style="width:120px">
          <el-option value="all" label="全部状态" />
          <el-option value="sent" label="已发送" />
          <el-option value="failed" label="失败" />
          <el-option value="pending" label="待发送" />
        </el-select>
        <span class="record-count">共 {{ filteredItems.length }} 条记录</span>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredItems" stripe style="width:100%">
          <el-table-column prop="id" label="ID" width="60" />
          <el-table-column prop="templateName" label="模板名称" min-width="140" />
          <el-table-column prop="recipient" label="收件人" min-width="130" />
          <el-table-column label="渠道" width="110">
            <template #default="{ row }">
              {{ channelLabels[row.channel] || row.channel }}
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="statusType[row.status]" size="small">{{ statusLabels[row.status] }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="sentAt" label="发送时间" width="160" />
          <el-table-column label="错误信息" min-width="180">
            <template #default="{ row }">
              <span v-if="row.status === 'failed' && row.error" style="color:var(--el-color-danger);font-size:12px;">{{ row.error }}</span>
              <span v-else style="color:var(--el-text-color-secondary);font-size:12px;">-</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { mockNotificationAudit } from '@/data/mockData'

const channelLabels: Record<string, string> = {
  sms: '短信',
  app: 'App推送',
  email: '邮件',
}

const statusLabels: Record<string, string> = {
  sent: '已发送',
  failed: '失败',
  pending: '待发送',
}

const statusType: Record<string, string> = {
  sent: 'success',
  failed: 'danger',
  pending: 'warning',
}

const searchQuery = ref('')
const channelFilter = ref('all')
const statusFilter = ref('all')

const filteredItems = computed(() => {
  return mockNotificationAudit.filter(item => {
    if (searchQuery.value && !item.recipient.includes(searchQuery.value)) return false
    if (channelFilter.value !== 'all' && item.channel !== channelFilter.value) return false
    if (statusFilter.value !== 'all' && item.status !== statusFilter.value) return false
    return true
  })
})
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
