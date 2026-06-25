<template>
  <div>
    <div class="content-header fade-in">
      <h2>维保记录</h2>
      <p>设备保养、维修和检测记录审计</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索设备名称…" clearable style="width:200px" />
        <span class="record-count">共 {{ filteredRecords.length }} 条记录</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增记录</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredRecords" stripe style="width:100%">
          <el-table-column prop="recordId" label="记录ID" width="80" />
          <el-table-column prop="deviceName" label="设备名称" min-width="160" />
          <el-table-column label="类型" width="90">
            <template #default="{ row }">
              <el-tag :type="typeTagType(row.type)" size="small">{{ typeLabel(row.type) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="description" label="描述" min-width="200" show-overflow-tooltip />
          <el-table-column prop="handler" label="处理人" width="100" />
          <el-table-column prop="cost" label="费用(元)" width="100" align="right">
            <template #default="{ row }">
              {{ row.cost.toLocaleString() }}
            </template>
          </el-table-column>
          <el-table-column prop="happenedAt" label="发生时间" width="120" />
          <el-table-column label="操作" width="80" fixed="right">
            <template #default="{ row }">
              <el-button size="small" type="primary" link disabled>只看</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" title="新增维保记录" width="550px">
      <el-form label-position="top">
        <el-form-item label="设备" required>
          <el-select v-model="form.deviceId" style="width:100%" placeholder="选择设备">
            <el-option v-for="device in mockDevices" :key="device.deviceId" :value="device.deviceId" :label="device.deviceName" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="类型" required>
              <el-select v-model="form.type" style="width:100%" placeholder="选择类型">
                <el-option value="MAINTENANCE" label="保养" />
                <el-option value="REPAIR" label="维修" />
                <el-option value="INSPECTION" label="检测" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="处理人" required>
              <el-input v-model="form.handler" placeholder="请输入处理人" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="费用(元)" required>
              <el-input-number v-model="form.cost" :min="0" :precision="2" style="width:100%" placeholder="请输入费用" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="发生时间" required>
              <el-date-picker v-model="form.happenedAt" type="date" placeholder="选择日期" value-format="YYYY-MM-DD" style="width:100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="描述" required>
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="请输入维保描述" />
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
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { mockDevices, mockDeviceMaintenanceRecords } from '@/data/mockData'
import type { DeviceMaintenanceRecord } from '@/types'

const route = useRoute()

const searchQuery = ref('')
const records = ref<DeviceMaintenanceRecord[]>(JSON.parse(JSON.stringify(mockDeviceMaintenanceRecords)))
const modalOpen = ref(false)
const form = ref<Partial<DeviceMaintenanceRecord>>({})

const filteredRecords = computed(() => {
  return records.value.filter(r => {
    if (!searchQuery.value) return true
    return r.deviceName.includes(searchQuery.value)
  })
})

onMounted(() => {
  const deviceId = route.query.deviceId
  if (deviceId) {
    searchQuery.value = mockDevices.find(d => d.deviceId === Number(deviceId))?.deviceName || ''
  }
})

function typeTagType(type: string): string {
  const map: Record<string, string> = {
    MAINTENANCE: 'success',
    REPAIR: 'warning',
    INSPECTION: 'info',
  }
  return map[type] || 'info'
}

function typeLabel(type: string): string {
  const map: Record<string, string> = {
    MAINTENANCE: '保养',
    REPAIR: '维修',
    INSPECTION: '检测',
  }
  return map[type] || type
}

function openAddModal() {
  form.value = {
    deviceId: mockDevices[0]?.deviceId || 0,
    type: 'MAINTENANCE',
    description: '',
    handler: '',
    cost: 0,
    happenedAt: '',
  }
  modalOpen.value = true
}

function saveItem() {
  const device = mockDevices.find(d => d.deviceId === form.value.deviceId)
  const maxId = Math.max(...records.value.map(r => r.recordId), 0)
  const newRecord: DeviceMaintenanceRecord = {
    recordId: maxId + 1,
    deviceId: form.value.deviceId!,
    deviceName: device?.deviceName || '',
    type: form.value.type as DeviceMaintenanceRecord['type'],
    description: form.value.description || '',
    handler: form.value.handler || '',
    cost: form.value.cost || 0,
    happenedAt: form.value.happenedAt || '',
    createdAt: new Date().toISOString().slice(0, 10),
  }
  records.value.push(newRecord)
  modalOpen.value = false
}
</script>
