<template>
  <div>
    <div class="content-header fade-in">
      <h2>通知模板管理</h2>
      <p>管理系统通知模板</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索模板名称…" clearable style="width:200px" />
        <el-select v-model="typeFilter" style="width:140px">
          <el-option value="all" label="全部类型" />
          <el-option value="registration" label="挂号成功通知" />
          <el-option value="exam_result" label="检查报告完成通知" />
          <el-option value="lab_result" label="检验报告完成通知" />
          <el-option value="prescription_review" label="处方审核提醒" />
          <el-option value="ai_diagnosis" label="AI诊断完成通知" />
          <el-option value="inventory_warning" label="药品库存预警" />
        </el-select>
        <el-select v-model="channelFilter" style="width:120px">
          <el-option value="all" label="全部渠道" />
          <el-option value="sms" label="短信" />
          <el-option value="app" label="App推送" />
          <el-option value="email" label="邮件" />
        </el-select>
        <el-select v-model="statusFilter" style="width:120px">
          <el-option value="all" label="全部状态" />
          <el-option value="enabled" label="启用" />
          <el-option value="disabled" label="禁用" />
        </el-select>
        <span class="record-count">共 {{ filteredItems.length }} 条记录</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增通知模板</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredItems" stripe style="width:100%">
          <el-table-column prop="id" label="ID" width="60" />
          <el-table-column prop="name" label="名称" min-width="140" />
          <el-table-column label="类型" width="140">
            <template #default="{ row }">
              {{ typeLabels[row.type] || row.type }}
            </template>
          </el-table-column>
          <el-table-column label="渠道" width="100">
            <template #default="{ row }">
              {{ channelLabels[row.channel] || row.channel }}
            </template>
          </el-table-column>
          <el-table-column prop="title" label="标题" min-width="140" />
          <el-table-column label="启用状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">{{ row.enabled ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="updatedAt" label="更新时间" width="160" />
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-button v-if="row.enabled" size="small" type="warning" plain @click="toggleStatus(row)">禁用</el-button>
              <el-button v-else size="small" type="success" plain @click="toggleStatus(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingItem ? '编辑通知模板' : '新增通知模板'" width="550px">
      <el-form label-position="top">
        <el-form-item label="模板名称" required>
          <el-input v-model="form.name" placeholder="请输入模板名称" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="类型" required>
              <el-select v-model="form.type" style="width:100%" placeholder="选择类型">
                <el-option value="registration" label="挂号成功通知" />
                <el-option value="exam_result" label="检查报告完成通知" />
                <el-option value="lab_result" label="检验报告完成通知" />
                <el-option value="prescription_review" label="处方审核提醒" />
                <el-option value="ai_diagnosis" label="AI诊断完成通知" />
                <el-option value="inventory_warning" label="药品库存预警" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="渠道" required>
              <el-select v-model="form.channel" style="width:100%" placeholder="选择渠道">
                <el-option value="sms" label="短信" />
                <el-option value="app" label="App推送" />
                <el-option value="email" label="邮件" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="标题" required>
          <el-input v-model="form.title" placeholder="请输入通知标题" />
        </el-form-item>
        <el-form-item label="内容" required>
          <el-input v-model="form.content" type="textarea" :rows="4" placeholder="请输入通知内容，可使用 {变量名} 占位" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="modalOpen = false">取消</el-button>
        <el-button type="primary" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { mockNotificationTemplates } from '@/data/mockData'
import type { NotificationTemplate } from '@/types'

const typeLabels: Record<string, string> = {
  registration: '挂号成功通知',
  exam_result: '检查报告完成通知',
  lab_result: '检验报告完成通知',
  prescription_review: '处方审核提醒',
  ai_diagnosis: 'AI诊断完成通知',
  inventory_warning: '药品库存预警',
}

const channelLabels: Record<string, string> = {
  sms: '短信',
  app: 'App推送',
  email: '邮件',
}

const searchQuery = ref('')
const typeFilter = ref('all')
const channelFilter = ref('all')
const statusFilter = ref('all')
const items = ref<NotificationTemplate[]>(JSON.parse(JSON.stringify(mockNotificationTemplates)))
const modalOpen = ref(false)
const editingItem = ref<NotificationTemplate | null>(null)
const form = ref<Partial<NotificationTemplate>>({})

const filteredItems = computed(() => {
  return items.value.filter(a => {
    const matchSearch = !searchQuery.value || a.name.includes(searchQuery.value)
    const matchType = typeFilter.value === 'all' || a.type === typeFilter.value
    const matchChannel = channelFilter.value === 'all' || a.channel === channelFilter.value
    const matchStatus = statusFilter.value === 'all'
      || (statusFilter.value === 'enabled' && a.enabled)
      || (statusFilter.value === 'disabled' && !a.enabled)
    return matchSearch && matchType && matchChannel && matchStatus
  })
})

function openAddModal() {
  editingItem.value = null
  form.value = { name: '', type: 'registration', channel: 'sms', title: '', content: '', enabled: true }
  modalOpen.value = true
}

function openEditModal(item: NotificationTemplate) {
  editingItem.value = item
  form.value = { ...item }
  modalOpen.value = true
}

function saveItem() {
  if (editingItem.value) {
    Object.assign(editingItem.value, form.value)
  } else {
    const maxId = Math.max(...items.value.map(a => a.id), 0)
    items.value.push({
      ...form.value as NotificationTemplate,
      id: maxId + 1,
      updatedAt: new Date().toISOString().slice(0, 16).replace('T', ' '),
    })
  }
  modalOpen.value = false
}

function toggleStatus(item: NotificationTemplate) {
  item.enabled = !item.enabled
}
</script>
