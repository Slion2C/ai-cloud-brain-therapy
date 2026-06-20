<template>
  <div>
    <div class="section-card">
      <div class="filter-bar">
        <div class="filter-tabs">
          <button v-for="tab in tabs" :key="tab.key" class="filter-tab" :class="{ active: activeTab === tab.key }"
            @click="activeTab = tab.key">{{ tab.label }}</button>
        </div>
        <span class="rx-count">共 {{ filteredRx.length }} 项</span>
      </div>

      <div v-if="filteredRx.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><rect x="4" y="2" width="16" height="20" rx="2"/><path d="M9 8h6"/><path d="M9 12h6"/><path d="M9 16h4"/></svg>
        <h3>暂无待处理处方</h3>
        <p>所有处方已处理完毕</p>
      </div>

      <div v-else class="table-wrapper">
        <el-table :data="filteredRx" stripe style="width: 100%">
          <el-table-column prop="patient" label="患者" width="120" />
          <el-table-column prop="drug" label="药品" min-width="200" />
          <el-table-column prop="doctor" label="开单医生" width="100" />
          <el-table-column prop="date" label="开单时间" width="120" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="rxStatusTagType(row)" size="small" effect="plain">{{ statusLabel(row) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button v-if="row.status === 'approved'" type="primary" size="small" @click="dispenseRx(row.id)">确认发药</el-button>
              <span v-else style="color:var(--muted);font-size:13px;">{{ row.status === 'dispensed' ? '已发药' : '待审核' }}</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { ref, computed } from 'vue'

const tabs = [
  { key: 'approved', label: '待发药' },
  { key: 'dispensed', label: '已发药' },
  { key: 'all', label: '全部' },
]
const activeTab = ref('approved')

const allRx = ref([
  { id: 1, patient: '王建国', drug: '甘露醇注射液 250ml', doctor: '张明远', date: '2026-06-16', status: 'approved' },
  { id: 2, patient: '王建国', drug: '氨甲环酸注射液 5ml', doctor: '张明远', date: '2026-06-16', status: 'approved' },
  { id: 3, patient: '李秀英', drug: '氯吡格雷 75mg', doctor: '张明远', date: '2026-06-16', status: 'dispensed' },
])

const filteredRx = computed(() => {
  if (activeTab.value === 'all') return allRx.value
  return allRx.value.filter(r => r.status === activeTab.value)
})

function statusLabel(rx) {
  const map = { approved: '待发药', dispensed: '已发药', created: '待审核' }
  return map[rx.status] || rx.status
}

function rxStatusTagType(rx) {
  if (rx.status === 'approved') return 'warning'
  if (rx.status === 'dispensed') return 'success'
  return 'info'
}

function dispenseRx(id) {
  const rx = allRx.value.find(r => r.id === id)
  if (rx) rx.status = 'dispensed'
}
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.filter-tabs { display: flex; gap: 4px; }
.filter-tab { padding: 5px 14px; border-radius: 999px; font: 500 12px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; transition: all 0.15s; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.filter-tab:hover:not(.active) { background: var(--fg-soft); }
.rx-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
