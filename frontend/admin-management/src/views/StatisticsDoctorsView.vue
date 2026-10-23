<template>
  <div>
    <div class="doctors-toolbar fade-in">
      <div>
        <h3>医生挂号量排行</h3>
        <p>默认统计今日及此前 30 天，按挂号就诊日期统计；挂号量包含取消记录，完成量为已完成门诊。</p>
      </div>
      <el-button :loading="loading" @click="load">刷新数据</el-button>
    </div>
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <div v-loading="loading" class="section-card">
      <el-empty v-if="!loading && !error && !sortedRankings.length" description="统计期间暂无挂号记录" />
      <div v-show="sortedRankings.length && !error" ref="chartRef" style="width:100%;height:400px;"></div>
      <el-table v-if="!error && sortedRankings.length" :data="sortedRankings" stripe style="width:100%;margin-top:16px;" size="small">
        <el-table-column label="排名" width="60" type="index" />
        <el-table-column prop="doctorName" label="医生姓名" min-width="180">
          <template #default="{ row }">{{ row.doctorName }}<span v-if="row.doctorName === '未关联医生'">（ID {{ row.doctorId }}）</span></template>
        </el-table-column>
        <el-table-column prop="departmentName" label="科室" width="140" />
        <el-table-column prop="visitCount" label="挂号量" width="100" />
        <el-table-column prop="completedVisitCount" label="完成门诊量" width="110" />
        <el-table-column label="完成率" width="100">
          <template #default="{ row }">{{ (row.completionRate * 100).toFixed(1) }}%</template>
        </el-table-column>
        <el-table-column prop="prescriptionCount" label="处方量" width="100" />
        <el-table-column prop="highRiskPrescriptionCount" label="高风险处方" width="110" />
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, computed, nextTick } from 'vue'
import * as echarts from 'echarts'
import { useDoctorRankings } from '@/composables/useStatistics'

const { items, loading, fetch } = useDoctorRankings()
const error = ref('')

let chart: echarts.ECharts | null = null
const chartRef = ref<HTMLDivElement>()

const sortedRankings = computed(() => [...items.value].sort((a, b) => b.visitCount - a.visitCount))

let disposed = false
const resizeChart = () => chart?.resize()
async function load() {
  error.value = ''
  try {
    await fetch()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '医生统计加载失败'
    return
  }
  await nextTick()
  if (!disposed && chartRef.value && sortedRankings.value.length) {
    chart ??= echarts.init(chartRef.value)
    chart.resize()
    chart.setOption({
      tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
      title: { text: '医生挂号量排行', left: 'center' },
      grid: { left: '3%', right: '8%', bottom: '3%', containLabel: true },
      xAxis: { type: 'value', minInterval: 1 },
      yAxis: { type: 'category', data: sortedRankings.value.map(d => d.doctorName === '未关联医生' ? `${d.doctorName}（ID ${d.doctorId}）` : d.doctorName), inverse: true },
      series: [{
        name: '挂号量', type: 'bar', label: { show: true, position: 'right' }, data: sortedRankings.value.map(d => ({
          value: d.visitCount,
          itemStyle: { color: '#078760' }
        })),
      }],
    }, true)
  }
}
onMounted(() => {
  window.addEventListener('resize', resizeChart)
  void load()
})
onBeforeUnmount(() => { disposed = true; window.removeEventListener('resize', resizeChart); chart?.dispose() })
</script>

<style scoped>
.doctors-toolbar {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}

.doctors-toolbar h3 {
  margin: 0 0 6px;
  font-size: 18px;
  line-height: 1.4;
}

.doctors-toolbar p {
  margin: 0;
  color: var(--muted);
  font-size: 13px;
  line-height: 1.7;
}

@media (max-width: 767px) {
  .doctors-toolbar {
    flex-direction: column;
  }
}
</style>
