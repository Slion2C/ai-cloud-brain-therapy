<template>
  <div>
    <div class="page-header">
      <h2>药房发药</h2>
    </div>

    <div class="filter-bar">
      <div class="filter-bar__row">
        <el-input v-model="searchQuery" placeholder="搜索患者姓名 / 处方编号" clearable style="width:260px" @input="onSearchInput" />
        <el-button size="default" type="primary" @click="loadList">刷新</el-button>
        <span class="filter-bar__count">{{ filteredList.length }} 项</span>
      </div>
      <div class="filter-bar__tabs">
        <button class="filter-tab" :class="{ active: activeTab === 'all' }" @click="activeTab = 'all'">全部</button>
        <button
          v-for="t in countTabs" :key="t.key"
          class="filter-tab" :class="{ active: activeTab === t.key }"
          @click="activeTab = t.key"
        >{{ t.label }}<span class="filter-tab__badge">{{ t.count }}</span></button>
      </div>
    </div>

    <el-table :data="filteredList" stripe v-loading="loading" style="width:100%">
      <el-table-column label="患者" min-width="120">
        <template #default="{ row }">
          <div class="patient-cell">
            <span class="patient-avatar">{{ (row.patientName || '?')[0] }}</span>
            <span>{{ row.patientName }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="prescriptionNo" label="处方编号" width="160" />
      <el-table-column label="药品" min-width="160">
        <template #default="{ row }">
          <div class="drug-cell">
            <div v-for="(item, i) in (row.items || [])" :key="i" class="drug-item">
              <span class="drug-name">{{ item.drugName }}</span>
              <span class="drug-spec">{{ item.specification }}</span>
              <span class="drug-qty">×{{ item.quantity }}</span>
            </div>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="doctorName" label="开单医生" width="100" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 'PENDING_DISPENSE' ? 'warning' : 'success'" size="small" effect="plain">
            {{ row.status === 'PENDING_DISPENSE' ? '待发药' : '已发药' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="diagnosis" label="诊断" min-width="120">
        <template #default="{ row }">
          <span class="diag-text">{{ row.diagnosis || '—' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120" class-name="action-col">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'PENDING_DISPENSE'"
            size="small" type="primary"
            @click="dispenseRx(row)"
          >确认发药</el-button>
          <span v-else class="done-text">已发药</span>
        </template>
      </el-table-column>
    </el-table>

    <el-empty v-if="!loading && filteredList.length === 0" description="暂无待发药处方" />
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { useDoctorPharmacy } from '@/composables/useDoctorPharmacy'

const { fetchPharmacyDispenseList, confirmPharmacyDispense } = useDoctorPharmacy()

const loading = ref(false)
const searchQuery = ref('')
const activeTab = ref('all')
const list = ref([])

const countTabs = computed(() => [
  { key: 'pending', label: '待发药', count: list.value.filter(i => i.status === 'PENDING_DISPENSE').length },
  { key: 'dispensed', label: '已发药', count: list.value.filter(i => i.status === 'DISPENSED').length },
])

const filteredList = computed(() => {
  let res = list.value
  if (activeTab.value === 'pending') res = res.filter(i => i.status === 'PENDING_DISPENSE')
  if (activeTab.value === 'dispensed') res = res.filter(i => i.status === 'DISPENSED')
  if (searchQuery.value.trim()) {
    const q = searchQuery.value.trim().toLowerCase()
    res = res.filter(i =>
      (i.patientName || '').toLowerCase().includes(q) ||
      (i.prescriptionNo || '').toLowerCase().includes(q)
    )
  }
  return res
})

async function loadList() {
  loading.value = true
  try {
    list.value = await fetchPharmacyDispenseList()
  } catch (e) {
    console.error('加载处方列表失败', e)
    list.value = []
  } finally {
    loading.value = false
  }
}

let searchTimer
function onSearchInput() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {}, 200)
}

async function dispenseRx(row) {
  try {
    await confirmPharmacyDispense({ prescriptionId: row.prescriptionId })
    row.status = 'DISPENSED'
    ElMessage.success('发药成功')
  } catch (e) {
    ElMessage.error(e.message || '发药失败')
  }
}

onMounted(loadList)
</script>

<style scoped>
.page-header {
  margin-bottom: 20px;
}
.page-header h2 {
  font: 600 20px/1.3 var(--font-body, system-ui, sans-serif);
  margin: 0;
}

.filter-bar {
  margin-bottom: 16px;
}
.filter-bar__row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 10px;
}
.filter-bar__count {
  font: 400 12px/1 var(--font-body, system-ui, sans-serif);
  color: var(--el-text-color-secondary, oklch(48% 0.01 160));
  margin-left: auto;
  white-space: nowrap;
}
.filter-bar__tabs {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}
.filter-tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 14px;
  border-radius: 999px;
  font: 500 13px/1 var(--font-body, system-ui, sans-serif);
  border: 1px solid var(--el-border-color, oklch(89% 0.007 160));
  background: transparent;
  color: var(--el-text-color-secondary, oklch(48% 0.01 160));
  cursor: pointer;
  transition: all 0.15s ease;
  outline: none;
}
.filter-tab:hover {
  border-color: var(--el-color-primary, oklch(54% 0.12 160));
  color: var(--el-color-primary, oklch(54% 0.12 160));
}
.filter-tab.active {
  background: var(--el-color-primary-light-8, color-mix(in oklch, oklch(54% 0.12 160) 14%, transparent));
  color: var(--el-color-primary, oklch(54% 0.12 160));
  border-color: transparent;
}
.filter-tab__badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  height: 16px;
  padding: 0 5px;
  border-radius: 8px;
  font: 600 10px/1 var(--font-mono, monospace);
  background: var(--el-color-primary-light-7);
  color: var(--el-color-primary);
}
.filter-tab:not(.active) .filter-tab__badge {
  background: var(--el-fill-color-light, oklch(93% 0.008 160));
  color: var(--el-text-color-secondary, oklch(48% 0.01 160));
}

.patient-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}
.patient-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--el-color-primary-light-8);
  color: var(--el-color-primary);
  display: grid;
  place-items: center;
  font: 600 12px/1 system-ui, sans-serif;
  flex-shrink: 0;
}
.drug-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.drug-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
}
.drug-name {
  font-weight: 500;
}
.drug-spec {
  font-size: 11px;
  color: var(--el-text-color-secondary);
}
.drug-qty {
  font-size: 11px;
  color: var(--el-text-color-secondary);
  font-family: var(--font-mono, monospace);
}
.diag-text {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.done-text {
  font-size: 12px;
  color: var(--el-color-success);
}
.action-col :deep(.cell) {
  padding-left: 0;
  display: flex;
  gap: 8px;
}
</style>
