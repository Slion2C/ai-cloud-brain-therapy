<template>
  <div>
    <div class="content-header fade-in">
      <h2>处方风险</h2>
      <p>处方风险分布与高风险处方列表</p>
    </div>
    <div class="section-card">
      <div ref="chartRef" style="width:100%;height:360px;max-width:500px;margin:0 auto;"></div>
      <el-table :data="riskData" stripe style="width:100%;margin-top:16px;" size="small">
        <el-table-column label="风险等级" width="120">
          <template #default="{ row }">
            <el-tag :type="row.label === '低风险' ? 'success' : row.label === '中风险' ? 'warning' : 'danger'" size="small">{{ row.label }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="value" label="处方数量" width="120" />
        <el-table-column label="占比" width="120">
          <template #default="{ row }">{{ ((row.value / total) * 100).toFixed(1) }}%</template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, computed } from 'vue'
import * as echarts from 'echarts'
import { mockDashboardStats } from '@/data/mockData'

let chart: echarts.ECharts | null = null
const chartRef = ref<HTMLDivElement>()

const riskData = [
  { label: '低风险', value: 60, color: '#67C23A' },
  { label: '中风险', value: 25, color: '#E6A23C' },
  { label: '高风险', value: mockDashboardStats.highRiskPrescriptions, color: '#F56C6C' },
]

const total = computed(() => riskData.reduce((s, d) => s + d.value, 0))

onMounted(() => {
  if (chartRef.value) {
    chart = echarts.init(chartRef.value)
    chart.setOption({
      tooltip: { trigger: 'item', formatter: '{b}: {c}张 ({d}%)' },
      title: { text: '处方风险分布', left: 'center' },
      series: [{
        type: 'pie', radius: ['40%', '65%'], center: ['50%', '55%'],
        data: riskData.map(d => ({ name: d.label, value: d.value, itemStyle: { color: d.color } })),
        label: { formatter: '{b}\n{d}%' },
      }],
    })
  }
  window.addEventListener('resize', () => chart?.resize())
})
onBeforeUnmount(() => { chart?.dispose() })
</script>
