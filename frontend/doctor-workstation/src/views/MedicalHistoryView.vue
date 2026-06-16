<template>
  <div>
    <div class="content-header fade-in">
      <h2>病历首页</h2>
      <p>查看和更新患者病历</p>
    </div>

    <!-- Patient selector (when no patientId or switch) -->
    <div class="section-card mb-md">
      <div class="patient-select-bar">
        <label for="mr-patient-select" class="select-label">选择患者：</label>
        <select id="mr-patient-select" class="form-control patient-select" v-model="selectedPatientId" @change="loadPatient">
          <option value="0">-- 请选择患者 --</option>
          <option v-for="p in mockPatients" :key="p.id" :value="p.id">
            {{ p.queNo }} {{ p.name }} ({{ p.gender }} · {{ p.age }}岁)
          </option>
        </select>
        <router-link v-if="selectedPatientId > 0" :to="'/patient-detail?id=' + selectedPatientId" class="btn btn-sm btn-ghost">查看详情</router-link>
      </div>
    </div>

    <template v-if="selectedPatientId > 0 && currentPatient">
      <!-- Patient info card -->
      <div class="section-card mb-md patient-summary fade-in">
        <div class="summary-header">
          <div class="summary-avatar">{{ currentPatient.name[0] }}</div>
          <div class="summary-info">
            <h3>{{ currentPatient.name }}
              <span class="badge" :class="'risk-' + currentPatient.risk">{{ riskLabel(currentPatient.risk) }}</span>
              <span v-if="currentPatient.allergy" class="badge badge-danger">过敏: {{ currentPatient.allergy }}</span>
            </h3>
            <div class="summary-meta">
              {{ currentPatient.gender }} · {{ currentPatient.age }} 岁 · 排队号 {{ currentPatient.queNo }} ·
              就诊状态: <span class="status-tag" :class="currentPatient.status">{{ statusLabel(currentPatient.status) }}</span>
            </div>
            <p class="summary-complaint">主诉: {{ currentPatient.complaint }}</p>
          </div>
          <div class="summary-actions">
            <router-link :to="'/consultation-record?patientId=' + currentPatient.id" class="btn btn-sm btn-primary">看诊</router-link>
            <router-link :to="'/prescription?patientId=' + currentPatient.id" class="btn btn-sm btn-primary">处方</router-link>
          </div>
        </div>
      </div>

      <!-- History + Orders -->
      <div class="grid-2 mb-md">
        <div class="section-card">
          <div class="section-title">历史就诊记录</div>
          <div class="section-body card-list-body">
            <div v-for="(h, i) in historyRecords" :key="i" class="history-item" :class="{ 'no-border': i === historyRecords.length - 1 }">
              <div class="history-date">{{ h.date }}</div>
              <div class="history-diag">{{ h.diagnosis }}</div>
              <div class="history-dept">{{ h.dept }} · {{ h.doctor }}</div>
            </div>
            <div v-if="historyRecords.length === 0" class="empty-hint">暂无历史就诊记录</div>
          </div>
        </div>
        <div class="section-card">
          <div class="section-title">本次检查/检验</div>
          <div class="section-body card-list-body">
            <div v-for="o in patientOrders" :key="o.id" class="order-item" :class="{ 'no-border': o === patientOrders[patientOrders.length-1] }">
              <div class="order-item-header">
                <span class="badge" :class="o.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ o.type === 'lab' ? '检验' : '检查' }}</span>
                <strong>{{ o.category }}</strong>
                <span class="status-tag" :class="o.status === 'completed' ? 'done' : 'wait'" style="margin-left:auto;">
                  {{ o.status === 'completed' ? '已完成' : '待结果' }}
                </span>
              </div>
              <div v-if="o.status === 'completed' && o.result" class="order-result">{{ o.result }}</div>
            </div>
            <div v-if="patientOrders.length === 0" class="empty-hint">暂无检查/检验记录</div>
          </div>
        </div>
      </div>

      <!-- Quick actions -->
      <div class="quick-actions">
        <router-link :to="'/orders/exam/create?patientId=' + currentPatient.id" class="btn btn-outline">+ 检查申请</router-link>
        <router-link :to="'/orders/lab/create?patientId=' + currentPatient.id" class="btn btn-outline">+ 检验申请</router-link>
        <router-link :to="'/outpatient-confirm' + '?patientId=' + currentPatient.id" class="btn btn-secondary">门诊确认</router-link>
      </div>
    </template>

    <!-- No patient selected -->
    <div v-else class="state-box">
      <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v5"/><path d="M12 16v.5"/></svg>
      <h3>请选择患者</h3>
      <p>从上方下拉框选择患者以查看病历</p>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { mockPatients, mockOrders } from '@/data/mockData'

const route = useRoute()

const selectedPatientId = ref(0)

const currentPatient = computed(() =>
  mockPatients.find(p => p.id === selectedPatientId.value)
)

const patientOrders = computed(() =>
  mockOrders.filter(o => o.patientId === selectedPatientId.value)
)

const historyRecords = computed(() => {
  const allHistory = {
    1: [
      { date: '2025-12-03', diagnosis: '高血压病 2 级（中危组）', dept: '心血管内科', doctor: '李明 副主任医师' },
      { date: '2025-08-15', diagnosis: '2 型糖尿病', dept: '内分泌科', doctor: '王芳 主治医师' },
      { date: '2024-06-20', diagnosis: '腔隙性脑梗死', dept: '神经内科', doctor: '张明远 主任医师' },
    ],
    2: [
      { date: '2025-11-20', diagnosis: '脑梗死恢复期', dept: '神经内科', doctor: '张明远 主任医师' },
      { date: '2025-05-10', diagnosis: '高血压病 1 级', dept: '心血管内科', doctor: '李明 副主任医师' },
    ],
    3: [
      { date: '2025-10-15', diagnosis: '社区获得性肺炎', dept: '呼吸内科', doctor: '王丽 主治医师' },
    ],
    4: [
      { date: '2025-09-08', diagnosis: '焦虑状态', dept: '神经内科', doctor: '张明远 主任医师' },
    ],
    5: [
      { date: '2025-07-22', diagnosis: '短暂性脑缺血发作', dept: '神经内科', doctor: '张明远 主任医师' },
    ],
    7: [
      { date: '2025-12-18', diagnosis: '椎基底动脉供血不足', dept: '神经内科', doctor: '张明远 主任医师' },
    ],
  }
  return allHistory[selectedPatientId.value] || []
})

function riskLabel(r) {
  return { high: '高风险', mid: '中风险', low: '低风险' }[r] || ''
}

function statusLabel(s) {
  return { wait: '待诊', treating: '就诊中', done: '已完成' }[s] || ''
}

function loadPatient() {
  // trigger reactivity
}

onMounted(() => {
  const pid = Number(route.query.patientId)
  if (pid && mockPatients.find(p => p.id === pid)) {
    selectedPatientId.value = pid
  }
})
</script>

<style scoped>
.patient-select-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; flex-wrap: wrap; }
.select-label { font: 500 13px/1 var(--font-body); color: var(--fg); white-space: nowrap; }
.patient-select { flex: 1; min-width: 180px; padding: 8px 12px; font-size: 13px; }

.mb-md { margin-bottom: 16px; }
.grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.no-border { border-bottom: 0 !important; }

.patient-summary { padding: 0; }
.summary-header { display: flex; align-items: flex-start; gap: 16px; padding: 20px; flex-wrap: wrap; }
.summary-avatar { width: 48px; height: 48px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 700 18px/1 var(--font-display); flex-shrink: 0; }
.summary-info { flex: 1; min-width: 0; }
.summary-info h3 { font: 600 16px/1.3 var(--font-display); display: flex; align-items: center; gap: 6px; flex-wrap: wrap; margin: 0; }
.summary-meta { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin-top: 6px; }
.summary-complaint { font: 400 13px/1.4 var(--font-body); color: var(--fg); margin-top: 6px; background: var(--bg); padding: 8px 10px; border-radius: 6px; }
.summary-actions { display: flex; gap: 6px; align-items: flex-start; flex-shrink: 0; }

.card-list-body { padding: 0 20px; }
.history-item, .order-item { padding: 10px 0; border-bottom: 1px solid var(--border); }
.history-date { font: 400 11px/1 var(--font-body); color: var(--muted); }
.history-diag { font: 500 13px/1.3 var(--font-body); margin: 3px 0; }
.history-dept { font: 400 11px/1 var(--font-body); color: var(--muted); }
.order-item-header { display: flex; align-items: center; gap: 6px; font-size: 13px; }
.order-result { font: 400 12px/1.4 var(--font-body); color: var(--muted); background: var(--bg); padding: 8px 10px; border-radius: 6px; margin-top: 6px; white-space: pre-wrap; }
.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 14px 0; text-align: center; }

.quick-actions { display: flex; gap: 10px; justify-content: center; flex-wrap: wrap; padding: 8px 0; }
</style>
