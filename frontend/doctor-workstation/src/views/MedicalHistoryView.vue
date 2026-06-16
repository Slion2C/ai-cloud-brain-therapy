<template>
  <div>
    <div class="content-header fade-in">
      <h2>历史病历</h2>
      <p>患者历史就诊记录查询</p>
    </div>

    <div v-if="loading" class="state-box">
      <div class="spinner"></div>
      <h3>加载中...</h3>
      <p>正在获取病历数据</p>
    </div>

    <div v-else class="grid-2">
      <div v-for="rec in records" :key="rec.id" class="section-card fade-in">
        <div class="section-title">{{ rec.patient }} <span class="badge" :class="'risk-' + rec.risk" style="margin-left:8px;">{{ riskLabel(rec.risk) }}</span></div>
        <div class="section-body">
          <div class="detail-row"><span class="detail-label">日期</span><span class="detail-value">{{ rec.date }}</span></div>
          <div class="detail-row"><span class="detail-label">科室</span><span class="detail-value">{{ rec.dept }}</span></div>
          <div class="detail-row"><span class="detail-label">诊断</span><span class="detail-value">{{ rec.diagnosis }}</span></div>
          <div class="detail-row no-border"><span class="detail-label">医生</span><span class="detail-value">{{ rec.doctor }}</span></div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'

const loading = ref(true)

function riskLabel(r) { return { high: '高风险', mid: '中风险', low: '低风险' }[r] || '' }

const records = ref([
  { id: 1, patient: '王建国', risk: 'high', date: '2025-12-03', dept: '心血管内科', diagnosis: '高血压病 2 级（中危组）', doctor: '李明 副主任医师' },
  { id: 2, patient: '李秀英', risk: 'mid', date: '2025-11-20', dept: '神经内科', diagnosis: '脑梗死恢复期', doctor: '张明远 主任医师' },
  { id: 3, patient: '陈志强', risk: 'low', date: '2025-10-15', dept: '呼吸内科', diagnosis: '社区获得性肺炎', doctor: '王丽 主治医师' },
  { id: 4, patient: '赵丽华', risk: 'low', date: '2025-09-08', dept: '神经内科', diagnosis: '焦虑状态', doctor: '张明远 主任医师' },
])

onMounted(() => { setTimeout(() => { loading.value = false }, 600) })
</script>

<style scoped>
.no-border { border-bottom: 0; }
</style>
