<template>
  <div>
    <div class="content-header fade-in">
      <h2>使用记录</h2>
      <p>设备使用记录审计</p>
    </div>

    <div class="section-card">
      <div class="filter-bar">
        <el-input v-model="searchDeviceQuery" placeholder="搜索设备名称…" clearable style="width:200px" />
        <el-input v-model="searchPatientQuery" placeholder="搜索患者姓名…" clearable style="width:200px" />
        <span class="record-count">共 {{ filteredRecords.length }} 条记录</span>
      </div>

      <div class="table-wrapper">
        <el-table :data="filteredRecords" stripe style="width:100%">
          <el-table-column prop="usageId" label="使用ID" width="80" />
          <el-table-column prop="deviceName" label="设备名称" min-width="160" />
          <el-table-column prop="examOrderNo" label="检查单号" width="120" />
          <el-table-column prop="examOrderId" label="检查单ID" width="120" />
          <el-table-column prop="patientName" label="患者姓名" width="100" />
          <el-table-column prop="doctorName" label="开单医生" width="100" />
          <el-table-column prop="usedAt" label="使用时间" width="160" />
          <el-table-column prop="duration" label="时长(min)" width="100" align="right" />
          <el-table-column label="结果状态" width="100">
            <template #default="{ row }">
              <el-tag :type="row.resultStatus === 'COMPLETED' ? 'success' : 'warning'" size="small">{{ row.resultStatus }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useDeviceUsage } from '@/composables/useDevices'

const searchDeviceQuery = ref('')
const searchPatientQuery = ref('')

const { items: records, fetch: fetchRecords } = useDeviceUsage()

onMounted(() => fetchRecords())

const filteredRecords = computed(() => {
  return records.value.filter(r => {
    if (searchDeviceQuery.value && !r.deviceName.includes(searchDeviceQuery.value)) return false
    if (searchPatientQuery.value && !r.patientName.includes(searchPatientQuery.value)) return false
    return true
  })
})
</script>


<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
