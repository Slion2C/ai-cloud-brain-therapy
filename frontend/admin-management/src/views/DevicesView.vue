<template>
  <div>
    <div class="content-header fade-in">
      <h2>设备管理</h2>
      <p>管理医院设备信息</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索设备编号/名称…" clearable style="width:200px" />
        <el-select v-model="categoryFilter" style="width:130px" placeholder="设备分类">
          <el-option value="all" label="全部分类" />
          <el-option v-for="cat in categoryOptions" :key="cat.categoryId" :value="cat.categoryName" :label="cat.categoryName" />
        </el-select>
        <el-select v-model="departmentFilter" style="width:120px" placeholder="所属科室">
          <el-option value="all" label="全部科室" />
          <el-option v-for="dept in departmentOptions" :key="dept.id" :value="dept.name" :label="dept.name" />
        </el-select>
        <el-select v-model="statusFilter" style="width:120px" placeholder="设备状态">
          <el-option value="all" label="全部状态" />
          <el-option value="ENABLED" label="启用" />
          <el-option value="STOPPED" label="停用" />
          <el-option value="MAINTENANCE" label="维修" />
          <el-option value="ABNORMAL" label="异常" />
        </el-select>
        <span class="record-count">共 {{ filteredDevices.length }} 条记录</span>
        <el-button type="primary" size="small" @click="openAddModal">+ 新增设备</el-button>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredDevices" stripe style="width:100%">
          <el-table-column prop="deviceCode" label="设备编号" width="120" />
          <el-table-column prop="deviceName" label="设备名称" min-width="160" />
          <el-table-column prop="categoryName" label="分类" width="100" />
          <el-table-column prop="departmentName" label="科室" width="100" />
          <el-table-column prop="manufacturer" label="厂商" width="130" />
          <el-table-column prop="model" label="型号" width="150" />
          <el-table-column prop="location" label="位置" width="140" />
          <el-table-column prop="usageCount" label="使用次数" width="90" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="statusTagType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="240" fixed="right">
            <template #default="{ row }">
              <el-button size="small" @click="openEditModal(row)">编辑</el-button>
              <el-dropdown @command="(cmd) => changeDeviceStatus(row, cmd as DeviceStatus)">
                <el-button size="small">状态变更</el-button>
                <el-dropdown-menu>
                  <el-dropdown-item command="ENABLED">启用</el-dropdown-item>
                  <el-dropdown-item command="STOPPED">停用</el-dropdown-item>
                  <el-dropdown-item command="MAINTENANCE">维修</el-dropdown-item>
                  <el-dropdown-item command="ABNORMAL">异常</el-dropdown-item>
                </el-dropdown-menu>
              </el-dropdown>
              <el-button size="small" type="primary" link @click="viewMaintenance(row)">维保</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="modalOpen" :title="editingItem ? '编辑设备' : '新增设备'" width="600px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="设备编号" required>
              <el-input v-model="form.deviceCode" placeholder="如：CT-001" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="设备名称" required>
              <el-input v-model="form.deviceName" placeholder="请输入设备名称" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="设备分类" required>
              <el-select v-model="form.categoryId" style="width:100%" placeholder="选择分类">
                <el-option v-for="cat in catItems" :key="cat.categoryId" :value="cat.categoryId" :label="cat.categoryName" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="所属科室" required>
              <el-select v-model="form.departmentId" style="width:100%" placeholder="选择科室">
                <el-option v-for="dept in mockDepartments" :key="dept.id" :value="dept.id" :label="dept.name" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="厂商">
              <el-input v-model="form.manufacturer" placeholder="请输入厂商" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="型号">
              <el-input v-model="form.model" placeholder="请输入型号" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="位置">
              <el-input v-model="form.location" placeholder="如：门诊楼 3 层 CT 室" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="购买日期">
              <el-date-picker v-model="form.purchaseDate" type="date" placeholder="选择日期" value-format="YYYY-MM-DD" style="width:100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="3" placeholder="备注信息" />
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
import { useRouter } from 'vue-router'
import { useDevices, useDeviceCategories } from '@/composables/useDevices'
import { mockDepartments } from '@/mock/departments'
import type { Device } from '@/types'

type DeviceStatus = Device['status']

const router = useRouter()

const searchQuery = ref('')
const categoryFilter = ref('all')
const departmentFilter = ref('all')
const statusFilter = ref('all')
const { items: devices, fetch: fetchDevices, save: saveDevice, changeStatus } = useDevices()
const { items: catItems, fetch: fetchCats } = useDeviceCategories()
const modalOpen = ref(false)
const editingItem = ref<Device | null>(null)
const form = ref<Partial<Device>>({})

onMounted(() => {
  fetchDevices({ status: 'ENABLED', page: 1, pageSize: 200 })
  fetchCats()
})

const categoryOptions = computed(() => catItems.value)
const departmentOptions = computed(() => mockDepartments)

const filteredDevices = computed(() => {
  return devices.value.filter(d => {
    const matchSearch = !searchQuery.value || d.deviceCode.includes(searchQuery.value) || d.deviceName.includes(searchQuery.value)
    const matchCategory = categoryFilter.value === 'all' || d.categoryName === categoryFilter.value
    const matchDepartment = departmentFilter.value === 'all' || d.departmentName === departmentFilter.value
    const matchStatus = statusFilter.value === 'all' || d.status === statusFilter.value
    return matchSearch && matchCategory && matchDepartment && matchStatus
  })
})

function statusTagType(status: DeviceStatus): string {
  const map: Record<DeviceStatus, string> = {
    ENABLED: 'success',
    STOPPED: 'info',
    MAINTENANCE: 'warning',
    ABNORMAL: 'danger',
  }
  return map[status] || 'info'
}

function statusLabel(status: DeviceStatus): string {
  const map: Record<DeviceStatus, string> = {
    ENABLED: '启用',
    STOPPED: '停用',
    MAINTENANCE: '维修',
    ABNORMAL: '异常',
  }
  return map[status] || status
}

function openAddModal() {
  editingItem.value = null
  form.value = {
    deviceCode: '',
    deviceName: '',
    categoryId: catItems.value[0]?.categoryId || 0,
    departmentId: mockDepartments[0]?.id || 0,
    manufacturer: '',
    model: '',
    location: '',
    purchaseDate: '',
    remark: '',
    status: 'ENABLED',
  }
  modalOpen.value = true
}

function openEditModal(item: Device) {
  editingItem.value = item
  form.value = { ...item }
  modalOpen.value = true
}

function saveItem() {
  if (editingItem.value) {
    Object.assign(editingItem.value, form.value)
    updateCategoryName(editingItem.value)
    updateDepartmentName(editingItem.value)
  } else {
    const newDevice: Device = {
      ...form.value as Device,
      usageCount: 0,
      maintenanceCount: 0,
      abnormalCount: 0,
      lastMaintenanceAt: '',
      createdAt: new Date().toISOString().slice(0, 10),
      updatedAt: new Date().toISOString().slice(0, 10),
    }
    updateCategoryName(newDevice)
    updateDepartmentName(newDevice)
    saveDevice(newDevice, null)
  }
  modalOpen.value = false
}

function updateCategoryName(device: Device) {
  const cat = catItems.value.find(c => c.categoryId === device.categoryId)
  if (cat) device.categoryName = cat.categoryName
}

function updateDepartmentName(device: Device) {
  const dept = mockDepartments.find(d => d.id === device.departmentId)
  if (dept) device.departmentName = dept.name
}

function changeDeviceStatus(device: Device, status: DeviceStatus) {
  changeStatus({ deviceId: device.deviceId, status })
}

function viewMaintenance(device: Device) {
  router.push({ path: '/device-maintenance', query: { deviceId: device.deviceId } })
}
</script>


<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
