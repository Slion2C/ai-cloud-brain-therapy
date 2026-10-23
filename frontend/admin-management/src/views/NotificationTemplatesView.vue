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
        <el-select v-model="receiverTypeFilter" style="width:120px">
          <el-option value="all" label="全部接收方" />
          <el-option value="PATIENT" label="患者" />
          <el-option value="DOCTOR" label="医生" />
          <el-option value="ADMIN" label="管理员" />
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
          <el-table-column prop="sceneName" label="场景名称" min-width="140" />
          <el-table-column label="消息类型" width="140">
            <template #default="{ row }">
              {{ typeLabels[(row.messageType || '').toLowerCase()] || row.messageType }}
            </template>
          </el-table-column>
          <el-table-column label="接收方" width="100">
            <template #default="{ row }">
              {{ receiverTypeLabels[row.receiverType] || row.receiverType }}
            </template>
          </el-table-column>
          <el-table-column prop="titleTemplate" label="标题模板" min-width="140" />
          <el-table-column label="启用状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.templateEnabled ? 'success' : 'info'" size="small">{{ row.templateEnabled ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="updatedAt" label="更新时间" width="160" />
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-button v-if="row.templateEnabled" size="small" type="warning" plain @click="toggleStatus(row)">禁用</el-button>
              <el-button v-else size="small" type="success" plain @click="toggleStatus(row)">启用</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingItem ? '编辑通知模板' : '新增通知模板'" width="550px">
      <el-form label-position="top">
        <el-form-item label="场景名称" required>
          <el-input v-model="form.sceneName" placeholder="请输入场景名称" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="消息类型" required>
              <el-select v-model="form.messageType" style="width:100%" placeholder="选择类型">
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
            <el-form-item label="接收方" required>
              <el-select v-model="form.receiverType" style="width:100%" placeholder="选择接收方">
                <el-option value="PATIENT" label="患者" />
                <el-option value="DOCTOR" label="医生" />
                <el-option value="ADMIN" label="管理员" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="标题模板" required>
          <el-input v-model="form.titleTemplate" placeholder="请输入通知标题模板" />
        </el-form-item>
        <el-form-item label="内容模板" required>
          <el-input v-model="form.contentTemplate" type="textarea" :rows="4" placeholder="请输入通知内容模板，可使用 {变量名} 占位" />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="8">
            <el-form-item label="启用">
              <el-switch v-model="form.templateEnabled" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="WebSocket">
              <el-switch v-model="form.websocketEnabled" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="SSE">
              <el-switch v-model="form.sseEnabled" />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="modalOpen = false">取消</el-button>
        <el-button type="primary" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import type { NotificationTemplate } from '@/types'
import { useNotificationTemplates } from '@/composables/useNotification'

const typeLabels: Record<string, string> = {
  registration: '挂号成功通知',
  exam_result: '检查报告完成通知',
  lab_result: '检验报告完成通知',
  prescription_review: '处方审核提醒',
  ai_diagnosis: 'AI诊断完成通知',
  inventory_warning: '药品库存预警',
}

const receiverTypeLabels: Record<string, string> = {
  PATIENT: '患者',
  DOCTOR: '医生',
  ADMIN: '管理员',
}

const searchQuery = ref('')
const typeFilter = ref('all')
const receiverTypeFilter = ref('all')
const statusFilter = ref('all')
const { items, fetch } = useNotificationTemplates()
onMounted(() => fetch())
const modalOpen = ref(false)
const editingItem = ref<NotificationTemplate | null>(null)
const form = ref<Partial<NotificationTemplate>>({})

const filteredItems = computed(() => {
  return items.value.filter(a => {
    const matchSearch = !searchQuery.value || a.sceneName.includes(searchQuery.value)
    const matchType = typeFilter.value === 'all' || (a.messageType || '').toLowerCase() === typeFilter.value
    const matchReceiverType = receiverTypeFilter.value === 'all' || a.receiverType === receiverTypeFilter.value
    const matchStatus = statusFilter.value === 'all'
      || (statusFilter.value === 'enabled' && a.templateEnabled)
      || (statusFilter.value === 'disabled' && !a.templateEnabled)
    return matchSearch && matchType && matchReceiverType && matchStatus
  })
})

function openAddModal() {
  editingItem.value = null
  form.value = { sceneName: '', messageType: 'registration', receiverType: 'PATIENT', titleTemplate: '', contentTemplate: '', templateEnabled: true, websocketEnabled: false, sseEnabled: false }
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
  item.templateEnabled = !item.templateEnabled
}
</script>


<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
