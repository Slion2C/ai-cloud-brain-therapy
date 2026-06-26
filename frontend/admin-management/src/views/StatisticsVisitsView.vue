<template>
  <div>
    <div class="content-header fade-in">
      <h2>门诊量趋势</h2>
      <p>查看每日门诊量变化趋势</p>
    </div>
    <div class="section-card">
      <div class="filter-bar">
        <el-date-picker v-model="dateRange" type="daterange" range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期" size="small" />
      </div>
      <div ref="chartRef" style="width:100%;height:400px;"></div>
      <el-table :data="trendData" stripe style="width:100%;margin-top:16px;" size="small">
        <el-table-column prop="date" label="日期" width="120" />
        <el-table-column prop="registrations" label="挂号数" width="100" />
        <el-table-column prop="consultations" label="就诊数" width="100" />
        <el-table-column label="完成率" width="100">
          <template #default="{ row }">{{ (row.completionRate * 100).toFixed(1) }}%</template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, computed } from 'vue'
import * as echarts from 'echarts'

let chart: echarts.ECharts | null = null
const chartRef = ref<HTMLDivElement>()
const dateRange = ref<[Date, Date]>([new Date('2026-06-01'), new Date('2026-06-25')])

const trendData = computed(() => {
  const data = []
  const start = new Date(dateRange.value[0])
  const end = new Date(dateRange.value[1])
  let day = new Date(start)
  while (day <= end) {
    data.push({
      date: day.toISOString().slice(0, 10),
      registrations: Math.floor(Math.random() * 50) + 80,
      consultations: Math.floor(Math.random() * 40) + 60,
      completionRate: Math.random() * 0.15 + 0.82,
    })
    day.setDate(day.getDate() + 1)
  }
  return data
})

function renderChart() {
  if (!chartRef.value) return
  if (!chart) chart = echarts.init(chartRef.value)
  chart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: ['挂号数', '就诊数'] },
    xAxis: { type: 'category', data: trendData.value.map(d => d.date.slice(5)) },
    yAxis: { type: 'value' },
    grid: { left: '3%', right: '4%', bottom: '3%', containLabel: true },
    series: [
      { name: '挂号数', type: 'line', data: trendData.value.map(d => d.registrations), smooth: true, lineStyle: { color: '#409EFF' }, itemStyle: { color: '#409EFF' } },
      { name: '就诊数', type: 'line', data: trendData.value.map(d => d.consultations), smooth: true, lineStyle: { color: '#67C23A' }, itemStyle: { color: '#67C23A' } },
    ],
  })
}

onMounted(() => { renderChart(); window.addEventListener('resize', () => chart?.resize()) })
onBeforeUnmount(() => { chart?.dispose(); chart = null })
</script>


<style scoped>
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; border-bottom: 1px solid var(--border); flex-wrap: wrap; }
.record-count { font: 400 12px/1 var(--font-body); color: var(--muted); margin-left: auto; white-space: nowrap; }
</style>
