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
      <el-table :data="items" stripe style="width:100%;margin-top:16px;" size="small">
        <el-table-column prop="departmentName" label="科室名称" width="140" />
        <el-table-column prop="visitCount" label="挂号数" width="100" />
        <el-table-column prop="completedVisitCount" label="就诊数" width="100" />
        <el-table-column label="收入(元)" width="120">
          <template #default="{ row }">{{ (row.visitCount * 200).toLocaleString() }}</template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount } from 'vue'
import * as echarts from 'echarts'
import { useDepartmentStats } from '@/composables/useStatistics'

const { items, fetch: fetchDeptStats } = useDepartmentStats()

let pieChart: echarts.ECharts | null = null
let barChart: echarts.ECharts | null = null
const pieRef = ref<HTMLDivElement>()
const barRef = ref<HTMLDivElement>()

onMounted(async () => {
  await fetchDeptStats()
  if (pieRef.value) {
    pieChart = echarts.init(pieRef.value)
    pieChart.setOption({
      tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
      title: { text: '科室挂号量分布', left: 'center' },
      series: [{
        type: 'pie', radius: ['30%', '60%'], center: ['50%', '55%'],
        data: items.value.map(d => ({ name: d.departmentName, value: d.visitCount })),
        label: { formatter: '{b}: {d}%' },
      }],
    })
  }
  if (barRef.value) {
    barChart = echarts.init(barRef.value)
    barChart.setOption({
      tooltip: { trigger: 'axis' },
      title: { text: '科室收入对比', left: 'center' },
      xAxis: { type: 'category', data: items.value.map(d => d.departmentName), axisLabel: { rotate: 20 } },
      yAxis: { type: 'value' },
      series: [{ type: 'bar', data: items.value.map(d => d.visitCount * 200), itemStyle: { color: '#409EFF' } }],
    })
  }
  window.addEventListener('resize', () => { pieChart?.resize(); barChart?.resize() })
})
onBeforeUnmount(() => { pieChart?.dispose(); barChart?.dispose() })
</script>
