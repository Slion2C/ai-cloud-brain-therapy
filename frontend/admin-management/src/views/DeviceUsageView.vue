<template>
  <div>
    <div class="content-header fade-in">
      <h2>设备使用记录</h2>
      <p>追溯检查单、开单医生、执行医生与设备使用过程</p>
    </div>
    <el-alert title="检查医生确认设备并开始检查后自动登记，提交报告后更新完成状态。历史未核验与演示记录不计入真实使用统计。处理时长为登记至报告提交的时间，不代表设备实际开机时长。" type="info" :closable="false" show-icon />
    <div class="section-card" style="margin-top:16px">
      <div class="filter-bar">
        <el-select v-model="deviceId" placeholder="全部设备" clearable filterable style="width:220px" @change="search">
          <el-option v-for="device in devices" :key="device.deviceId" :value="device.deviceId" :label="device.deviceName" />
        </el-select>
        <el-input v-model="patientName" placeholder="患者姓名" clearable style="width:160px" @keyup.enter="search" @clear="search" />
        <el-date-picker v-model="dates" type="daterange" value-format="YYYY-MM-DD" start-placeholder="开始日期" end-placeholder="结束日期" style="max-width:290px" @change="search" />
        <el-button type="primary" :loading="loading" @click="search">查询 / 刷新</el-button>
        <span>共 {{ total }} 条记录</span>
      </div>
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <el-alert v-if="deviceError" :title="deviceError" type="warning" :closable="false" />
      <el-table :data="records" v-loading="loading" stripe empty-text="暂无设备使用记录，请在检查工作台确认设备后开始检查">
        <el-table-column prop="deviceName" label="设备名称" min-width="160" />
        <el-table-column prop="examOrderNo" label="检查单号" min-width="200" />
        <el-table-column prop="patientName" label="患者" width="110" />
        <el-table-column prop="doctorName" label="开单医生" width="120" />
        <el-table-column label="执行医生" width="120"><template #default="{ row }">{{ row.operatorName || '未记录' }}</template></el-table-column>
        <el-table-column label="开始时间" min-width="180"><template #default="{ row }">{{ time(row.usedAt) }}</template></el-table-column>
        <el-table-column label="完成时间" min-width="180"><template #default="{ row }">{{ time(row.completedAt) }}</template></el-table-column>
        <el-table-column label="处理时长" width="110"><template #default="{ row }">{{ row.duration == null ? '—' : row.duration + ' 分钟' }}</template></el-table-column>
        <el-table-column label="报告提交人" width="120"><template #default="{ row }">{{ row.completedByName || '未记录' }}</template></el-table-column>
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.resultStatus === 'COMPLETED' ? 'success' : 'warning'">{{ statusLabels[row.resultStatus] || row.resultStatus || '未知' }}</el-tag></template></el-table-column>
        <el-table-column label="数据来源" width="130" fixed="right"><template #default="{ row }"><el-tag :type="row.source === 'DOCTOR_WORKFLOW' ? 'success' : 'info'">{{ sourceLabels[row.source || 'LEGACY'] || '历史未核验' }}</el-tag></template></el-table-column>
      </el-table>
      <el-pagination v-model:current-page="page" :page-size="20" :total="total" layout="total, prev, pager, next" @current-change="load" style="padding:16px" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { get } from '@/api/client'
import { useDeviceUsage } from '@/composables/useDevices'
import type { Device } from '@/types'
const deviceId = ref<number>(), patientName = ref(''), dates = ref<[string, string] | null>(null), page = ref(1)
const devices = ref<Device[]>([]), deviceError = ref('')
const { items: records, total, loading, error, fetch } = useDeviceUsage()
const statusLabels: Record<string, string> = { COMPLETED: '已完成', PROCESSING: '检查中', CANCELLED: '已取消' }
const sourceLabels: Record<string, string> = { DOCTOR_WORKFLOW: '医生操作', DEMO: '演示数据', LEGACY: '历史未核验' }
const time = (value?: string) => value ? value.replace('T', ' ').slice(0, 19) : '—'
function load() { return fetch({ deviceId: deviceId.value, patientName: patientName.value.trim(), startDate: dates.value?.[0], endDate: dates.value?.[1], page: page.value, pageSize: 20 }) }
function search() { page.value = 1; void load() }
onMounted(async () => {
  void load()
  try {
    let next = 1, count = 0
    do {
      const response = await get<any>(`/api/admin/devices?page=${next++}&pageSize=200`)
      if (response.code !== 200) throw new Error(response.message || '设备列表加载失败')
      const batch = response.items ?? response.data?.items ?? []
      devices.value.push(...batch); count = response.total ?? response.data?.total ?? devices.value.length
      if (!batch.length) break
    } while (devices.value.length < count)
  } catch (e: any) { deviceError.value = e.message || '设备筛选加载失败' }
})
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 16px; flex-wrap: wrap; }
.filter-bar > span { margin-left: auto; font-size: 13px; color: var(--muted); }
</style>
