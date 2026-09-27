<template>
  <div>
    <div class="content-header fade-in">
      <h2>设备管理</h2>
      <p>管理医院设备信息</p>
    </div>

    <div class="device-summary" aria-label="设备概览">
      <div><span>设备总数</span><strong>{{ deviceStats?.totalDevices ?? devices.length }}</strong></div>
      <div><span>维修记录</span><strong>{{ deviceStats?.maintenanceCount ?? '—' }}</strong></div>
      <div><span>异常设备</span><strong class="danger-text">{{ deviceStats?.abnormalCount ?? abnormalCount }}</strong></div>
      <div><span>近期使用</span><strong>{{ deviceStats?.usageCount ?? '—' }}</strong></div>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchQuery" placeholder="搜索设备编号/名称…" clearable style="width:200px" />
        <el-select v-model="categoryFilter" style="width:130px" placeholder="设备分类">
          <el-option :value="null" label="全部分类" />
          <el-option v-for="cat in categoryOptions" :key="cat.categoryId" :value="cat.categoryId" :label="cat.categoryName" />
        </el-select>
        <el-select v-model="departmentFilter" style="width:120px" placeholder="所属科室">
          <el-option :value="null" label="全部科室" />
          <el-option v-for="dept in departmentOptions" :key="dept.departmentId" :value="dept.departmentId" :label="dept.name" />
        </el-select>
        <el-select v-model="statusFilter" style="width:120px" placeholder="设备状态">
          <el-option value="" label="全部状态" />
          <el-option value="ENABLED" label="启用" />
          <el-option value="USING" label="使用中" />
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
              <el-dropdown @command="(cmd: string) => changeDeviceStatus(row, cmd as DeviceStatus)">
                <el-button size="small">状态变更</el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="ENABLED">启用</el-dropdown-item>
                    <el-dropdown-item command="STOPPED">停用</el-dropdown-item>
                    <el-dropdown-item command="MAINTENANCE">维修</el-dropdown-item>
                    <el-dropdown-item command="ABNORMAL">异常</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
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
                <el-option v-for="dept in departmentOptions" :key="dept.departmentId" :value="dept.departmentId" :label="dept.name" />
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
import { ElMessage } from 'element-plus'
import { useRouter } from 'vue-router'
import { useDevices, useDeviceCategories } from '@/composables/useDevices'
import { useDeviceStats } from '@/composables/useStatistics'
import { useDepartments } from '@/composables/useDepartments'
import type { Device } from '@/types'

type DeviceStatus = Device['status']

const router = useRouter()

const searchQuery = ref('')
const categoryFilter = ref<number | null>(null)
const departmentFilter = ref<number | null>(null)
const statusFilter = ref('')
const { items: devices, fetch: fetchDevices, save: saveDevice, changeStatus } = useDevices()
const { items: catItems, fetch: fetchCats } = useDeviceCategories()
const { items: deptItems, fetch: fetchDepts } = useDepartments()
const { data: deviceStats, fetch: fetchDeviceStats } = useDeviceStats()
const modalOpen = ref(false)
const editingItem = ref<Device | null>(null)
const form = ref<Partial<Device>>({})

async function reloadDevices() {
  await fetchDevices({ page: 1, pageSize: 200 })
}

onMounted(async () => {
  await Promise.all([reloadDevices(), fetchCats(), fetchDepts()])
})

const categoryOptions = computed(() => catItems.value)
const departmentOptions = computed(() => deptItems.value)

const filteredDevices = computed(() => {
  return devices.value.filter(d => {
    const matchSearch = !searchQuery.value || d.deviceCode.includes(searchQuery.value) || d.deviceName.includes(searchQuery.value)
    const matchCategory = categoryFilter.value === null || d.categoryId === categoryFilter.value
    const matchDepartment = departmentFilter.value === null || d.departmentId === departmentFilter.value
    const matchStatus = !statusFilter.value || d.status === statusFilter.value
    return matchSearch && matchCategory && matchDepartment && matchStatus
  })
})
const abnormalCount = computed(() => devices.value.filter(device => device.status === 'ABNORMAL').length)

function statusTagType(status: DeviceStatus): string {
  const map: Record<DeviceStatus, string> = {
    ENABLED: 'success',
    USING: 'primary',
    STOPPED: 'info',
    MAINTENANCE: 'warning',
    ABNORMAL: 'danger',
  }
  return map[status] || 'info'
}

function statusLabel(status: DeviceStatus): string {
  const map: Record<DeviceStatus, string> = {
    ENABLED: '启用',
    USING: '使用中',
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
    departmentId: deptItems.value[0]?.departmentId,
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

async function saveItem() {
  if (!form.value.deviceCode || !form.value.deviceName || !form.value.categoryId || !form.value.departmentId) {
    ElMessage.warning('请完整填写设备编号、名称、分类和科室')
    return
  }
  try {
    await saveDevice({
      deviceId: editingItem.value?.deviceId,
      deviceCode: form.value.deviceCode,
      deviceName: form.value.deviceName,
      categoryId: form.value.categoryId,
      departmentId: form.value.departmentId,
      manufacturer: form.value.manufacturer || '',
      model: form.value.model || '',
      location: form.value.location || '',
      status: form.value.status || 'ENABLED',
      purchaseDate: form.value.purchaseDate || null,
      remark: form.value.remark || '',
    })
    await reloadDevices()
    modalOpen.value = false
    ElMessage.success(editingItem.value ? '设备已更新' : '设备已创建')
  } catch (error: any) {
    ElMessage.error(error?.message || '设备保存失败')
  }
}

async function changeDeviceStatus(device: Device, status: DeviceStatus) {
  try {
    await changeStatus({ deviceId: device.deviceId, status })
    await reloadDevices()
    ElMessage.success('设备状态已更新')
  } catch (error: any) {
    ElMessage.error(error?.message || '设备状态更新失败')
  }
}

function viewMaintenance(device: Device) {
  router.push({ path: '/device-maintenance', query: { deviceId: device.deviceId } })
}
</script>


<style scoped>
.device-summary { display:grid; grid-template-columns:repeat(4,minmax(0,1fr)); gap:10px; margin:0 0 18px; }
.device-summary > div { display:flex; flex-direction:column; gap:7px; padding:13px 15px; border:1px solid var(--border); border-radius:9px; background:var(--surface); }
.device-summary span { color:var(--muted); font-size:11px; }
.device-summary strong { font-size:22px; line-height:1; }
.device-summary .danger-text { color:var(--danger); }
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
@media (max-width: 700px) { .device-summary { grid-template-columns:repeat(2,1fr); } }
</style>
