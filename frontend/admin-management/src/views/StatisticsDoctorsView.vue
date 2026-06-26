<template>
  <div>
    <div class="content-header fade-in">
      <h2>医生排行</h2>
      <p>查看医生接诊量排行榜</p>
    </div>
    <div class="section-card">
      <div ref="chartRef" style="width:100%;height:400px;"></div>
      <el-table :data="sortedRankings" stripe style="width:100%;margin-top:16px;" size="small">
        <el-table-column label="排名" width="60" type="index" />
        <el-table-column prop="doctorName" label="医生姓名" width="120" />
        <el-table-column prop="departmentName" label="科室" width="140" />
        <el-table-column prop="consultationCount" label="接诊量" width="100" />
        <el-table-column label="完成率" width="100">
          <template #default="{ row }">{{ (row.completionRate * 100).toFixed(1) }}%</template>
        </el-table-column>
        <el-table-column prop="prescriptionCount" label="处方量" width="100" />
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, computed } from 'vue'
import * as echarts from 'echarts'
import { useDoctorRankings } from '@/composables/useStatistics'

const { items, fetch } = useDoctorRankings()

let chart: echarts.ECharts | null = null
const chartRef = ref<HTMLDivElement>()

const sortedRankings = computed(() => [...items.value].sort((a, b) => b.consultationCount - a.consultationCount))

onMounted(async () => {
  await fetch()
  if (chartRef.value) {
    chart = echarts.init(chartRef.value)
    chart.setOption({
      tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
      title: { text: '医生接诊量排行', left: 'center' },
      grid: { left: '3%', right: '8%', bottom: '3%', containLabel: true },
      xAxis: { type: 'value' },
      yAxis: { type: 'category', data: sortedRankings.value.map(d => d.doctorName), inverse: true },
      series: [{
        type: 'bar', data: sortedRankings.value.map(d => ({
          value: d.consultationCount,
          itemStyle: { color: d.consultationCount >= 30 ? '#F56C6C' : d.consultationCount >= 25 ? '#E6A23C' : '#409EFF' }
        })),
      }],
    })
  }
  window.addEventListener('resize', () => chart?.resize())
})
onBeforeUnmount(() => { chart?.dispose() })
</script>
