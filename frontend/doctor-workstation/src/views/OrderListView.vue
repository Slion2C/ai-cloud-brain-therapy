<template>
  <div>
    <div class="section-card">
      <div class="filter-bar">
        <div class="filter-tabs">
          <button v-for="tab in tabs" :key="tab.key" class="filter-tab" :class="{ active: activeTab === tab.key }"
            @click="activeTab = tab.key">{{ tab.label }}</button>
        </div>
        <span class="patient-count">共 {{ filteredOrders.length }} 项</span>
      </div>

      <div v-if="filteredOrders.length === 0" class="state-box">
        <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v4M12 16h.01"/></svg>
        <h3>暂无待处理项目</h3>
        <p>当前没有待处理的检查或检验申请</p>
      </div>

      <div v-else class="table-wrapper">
        <el-table :data="filteredOrders" stripe style="width: 100%">
          <el-table-column label="患者" width="120">
            <template #default="{ row }"><strong>{{ patientName(row.patientId) }}</strong></template>
          </el-table-column>
          <el-table-column prop="category" label="项目" min-width="180" />
          <el-table-column label="类型" width="80">
            <template #default="{ row }">
              <el-tag :type="row.type === 'lab' ? 'info' : 'primary'" size="small">{{ row.type === 'lab' ? '检验' : '影像' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createdAt" label="开单时间" width="160" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="row.status === 'completed' ? 'success' : 'warning'" size="small" effect="plain">{{ row.status === 'completed' ? '已完成' : '待处理' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button v-if="row.status === 'pending' && (isRole('lab') || isRole('imaging'))"
                type="primary" size="small" @click="$router.push('/orders/' + row.id + '/result')">上传结果</el-button>
              <span v-else style="color:var(--muted);font-size:13px;">已完成</span>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { ref, computed } from 'vue'
import { useRole } from '@/composables/useRole'
import { mockOrders } from '@/data/mockData'

const { isRole } = useRole()

const tabs = computed(() => {
  if (isRole('lab') || isRole('imaging')) {
    return [{ key: 'all', label: '全部' }, { key: 'pending', label: '待处理' }]
  }
  return [{ key: 'all', label: '全部' }, { key: 'pending', label: '待处理' }, { key: 'completed', label: '已完成' }]
})

const activeTab = ref('pending')

const filteredOrders = computed(() => {
  let list = mockOrders
  if (isRole('lab')) list = list.filter(o => o.type === 'lab')
  if (isRole('imaging')) list = list.filter(o => o.type === 'imaging')
  if (activeTab.value !== 'all') {
    list = list.filter(o => o.status === activeTab.value)
  }
  return list
})

const patients = { 1: '王建国', 5: '刘伟' }
function patientName(id) { return patients[id] || '未知' }
</script>

<style scoped>
.filter-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.filter-tabs { display: flex; gap: 4px; }
.filter-tab { padding: 5px 14px; border-radius: 999px; font: 500 12px/1 var(--font-body); border: 1px solid var(--border); background: transparent; color: var(--muted); cursor: pointer; transition: all 0.15s; }
.filter-tab.active { background: var(--accent-soft); color: var(--accent); border-color: transparent; }
.filter-tab:hover:not(.active) { background: var(--fg-soft); }
.patient-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
.table-actions { display: flex; gap: 6px; }
</style>
