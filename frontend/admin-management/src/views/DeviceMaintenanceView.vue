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
          <el-table-column prop="maintenanceId" label="记录ID" width="80" />
          <el-table-column prop="deviceName" label="设备名称" min-width="160" />
          <el-table-column label="类型" width="90">
            <template #default="{ row }">
              <el-tag :type="typeTagType(row.maintenanceType)" size="small">{{ typeLabel(row.maintenanceType) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="description" label="描述" min-width="200" show-overflow-tooltip />
          <el-table-column prop="operatorName" label="处理人" width="100" />
          <el-table-column prop="result" label="处理结果" min-width="180" show-overflow-tooltip />
          <el-table-column prop="maintenanceTime" label="发生时间" width="120" />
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
            <el-option v-for="device in devices" :key="device.deviceId" :value="device.deviceId" :label="device.deviceName" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="类型" required>
              <el-select v-model="form.maintenanceType" style="width:100%" placeholder="选择类型">
                <el-option value="ROUTINE" label="例行" />
                <el-option value="MAINTENANCE" label="保养" />
                <el-option value="REPAIR" label="维修" />
                <el-option value="INSPECTION" label="检测" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="处理人" required>
              <el-input v-model="form.operatorName" placeholder="请输入处理人" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="发生时间" required>
              <el-date-picker v-model="form.maintenanceTime" type="datetime" placeholder="选择日期和时间" value-format="YYYY-MM-DDTHH:mm:ss" style="width:100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="下次维护日期">
              <el-date-picker v-model="form.nextMaintenanceDate" type="date" placeholder="选择日期" value-format="YYYY-MM-DD" style="width:100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="描述" required>
          <el-input v-model="form.description" type="textarea" :rows="3" placeholder="请输入维保描述" />
        </el-form-item>
        <el-form-item label="处理结果">
          <el-input v-model="form.result" type="textarea" :rows="2" placeholder="请输入处理结果" />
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
import { ElMessage } from 'element-plus'
import { useDeviceMaintenance, useDevices } from '@/composables/useDevices'
import type { DeviceMaintenanceRecord } from '@/types'

const route = useRoute()

const searchQuery = ref('')
const { items: records, fetch: fetchRecords, save: saveRecord } = useDeviceMaintenance()
const { items: devices, fetch: fetchDevices } = useDevices()
const modalOpen = ref(false)
const form = ref<Partial<DeviceMaintenanceRecord>>({})

onMounted(() => {
  const deviceId = route.query.deviceId
  Promise.all([
    fetchRecords(deviceId ? { deviceId: Number(deviceId) } : undefined),
    fetchDevices({ page: 1, pageSize: 200 }),
  ]).then(() => {
    if (deviceId) searchQuery.value = devices.value.find(d => d.deviceId === Number(deviceId))?.deviceName || ''
  })
})

const filteredRecords = computed(() => {
  return records.value.filter(r => {
    if (!searchQuery.value) return true
    return r.deviceName.includes(searchQuery.value)
  })
})

function typeTagType(type: string): string {
  const map: Record<string, string> = {
    ROUTINE: 'success',
    MAINTENANCE: 'success',
    REPAIR: 'warning',
    INSPECTION: 'info',
  }
  return map[type] || 'info'
}

function typeLabel(type: string): string {
  const map: Record<string, string> = {
    ROUTINE: '例行',
    MAINTENANCE: '保养',
    REPAIR: '维修',
    INSPECTION: '检测',
  }
  return map[type] || type
}

function openAddModal() {
  form.value = {
    deviceId: devices.value[0]?.deviceId || 0,
    maintenanceType: 'ROUTINE',
    description: '',
    result: '',
    operatorName: '',
    maintenanceTime: '',
    nextMaintenanceDate: '',
  }
  modalOpen.value = true
}

async function saveItem() {
  const device = devices.value.find(d => d.deviceId === form.value.deviceId)
  await saveRecord({
    maintenanceId: 0,
    deviceId: form.value.deviceId!,
    deviceName: device?.deviceName || '',
    maintenanceType: form.value.maintenanceType as DeviceMaintenanceRecord['maintenanceType'],
    description: form.value.description || '',
    operatorName: form.value.operatorName || '',
    maintenanceTime: form.value.maintenanceTime || '',
    nextMaintenanceDate: form.value.nextMaintenanceDate || undefined,
    result: form.value.result || '',
    remark: form.value.remark || '',
    createdAt: new Date().toISOString().slice(0, 10),
  })
  modalOpen.value = false
  await fetchRecords()
}
</script>


<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
