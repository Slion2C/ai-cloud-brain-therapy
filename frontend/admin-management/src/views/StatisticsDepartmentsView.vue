<template>
  <div>
    <div class="content-header fade-in">
      <h2>科室分布</h2>
      <p>查看各科室挂号量与收入分布</p>
    </div>
    <div class="section-card">
      <div style="display:flex;gap:16px;flex-wrap:wrap;">
        <div ref="pieRef" style="flex:1;min-width:320px;height:360px;"></div>
        <div ref="barRef" style="flex:1;min-width:320px;height:360px;"></div>
      </div>
      <el-table :data="mockDepartmentStats" stripe style="width:100%;margin-top:16px;" size="small">
        <el-table-column prop="departmentName" label="科室名称" width="140" />
        <el-table-column prop="registrationCount" label="挂号数" width="100" />
        <el-table-column prop="consultationCount" label="就诊数" width="100" />
        <el-table-column label="收入(元)" width="120">
          <template #default="{ row }">{{ row.revenue.toLocaleString() }}</template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount } from 'vue'
import * as echarts from 'echarts'
import { mockDepartmentStats } from '@/data/mockData'

let pieChart: echarts.ECharts | null = null
let barChart: echarts.ECharts | null = null
const pieRef = ref<HTMLDivElement>()
const barRef = ref<HTMLDivElement>()

onMounted(() => {
  if (pieRef.value) {
    pieChart = echarts.init(pieRef.value)
    pieChart.setOption({
      tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
      title: { text: '科室挂号量分布', left: 'center' },
      series: [{
        type: 'pie', radius: ['30%', '60%'], center: ['50%', '55%'],
        data: mockDepartmentStats.map(d => ({ name: d.departmentName, value: d.registrationCount })),
        label: { formatter: '{b}: {d}%' },
      }],
    })
  }
  if (barRef.value) {
    barChart = echarts.init(barRef.value)
    barChart.setOption({
      tooltip: { trigger: 'axis' },
      title: { text: '科室收入对比', left: 'center' },
      xAxis: { type: 'category', data: mockDepartmentStats.map(d => d.departmentName), axisLabel: { rotate: 20 } },
      yAxis: { type: 'value' },
      series: [{ type: 'bar', data: mockDepartmentStats.map(d => d.revenue), itemStyle: { color: '#409EFF' } }],
    })
  }
  window.addEventListener('resize', () => { pieChart?.resize(); barChart?.resize() })
})
onBeforeUnmount(() => { pieChart?.dispose(); barChart?.dispose() })
</script>
