<template>
  <div>
    <div class="content-header fade-in">
      <h2>门诊确认</h2>
      <p>确认就诊完成，总结诊疗</p>
    </div>

    <!-- Patient selector -->
    <div class="section-card mb-md">
      <div class="patient-select-bar">
        <label for="patient-select" class="select-label">选择患者：</label>
        <select id="patient-select" class="form-control patient-select" v-model="selectedPatientId" @change="onPatientChange">
          <option v-for="p in activePatients" :key="p.id" :value="p.id">
            {{ p.queNo }} {{ p.name }} ({{ p.gender }} · {{ p.age }}岁) — {{ p.complaint.slice(0, 12) }}…
          </option>
        </select>
      </div>
    </div>

    <template v-if="currentPatient">
      <!-- Visit summary -->
      <div class="grid-2 mb-md">
        <div class="section-card">
          <div class="section-title">患者信息</div>
          <div class="section-body">
            <div class="detail-row"><span class="detail-label">姓名</span><span class="detail-value">{{ currentPatient.name }}</span></div>
            <div class="detail-row"><span class="detail-label">性别/年龄</span><span class="detail-value">{{ currentPatient.gender }} · {{ currentPatient.age }} 岁</span></div>
            <div class="detail-row"><span class="detail-label">主诉</span><span class="detail-value">{{ currentPatient.complaint }}</span></div>
            <div v-if="currentPatient.allergy" class="detail-row no-border">
              <span class="detail-label">过敏史</span>
              <span class="detail-value text-danger">{{ currentPatient.allergy }}</span>
            </div>
          </div>
        </div>
        <div class="section-card">
          <div class="section-title">就诊摘要</div>
          <div class="section-body">
            <div class="detail-row"><span class="detail-label">诊断</span><span class="detail-value">{{ diagnosis }}</span></div>
            <div class="detail-row"><span class="detail-label">已开检查</span><span class="detail-value">{{ patientOrders.filter(o => o.type === 'imaging').length }} 项</span></div>
            <div class="detail-row"><span class="detail-label">已开检验</span><span class="detail-value">{{ patientOrders.filter(o => o.type === 'lab').length }} 项</span></div>
            <div class="detail-row no-border"><span class="detail-label">就诊状态</span><span class="detail-value"><span class="badge badge-warning">{{ statusText }}</span></span></div>
          </div>
        </div>
      </div>

      <!-- Orders placed this visit -->
      <div class="section-card mb-md">
        <div class="section-title">本次开单记录</div>
        <div class="section-body card-list-body">
          <div v-for="o in patientOrders" :key="o.id" class="order-row" :class="{'no-border': o === patientOrders[patientOrders.length-1]}">
            <div class="order-row-header">
              <span class="badge" :class="o.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ o.type === 'lab' ? '检验' : '检查' }}</span>
              <strong>{{ o.category }}</strong>
              <span class="status-tag" :class="o.status === 'completed' ? 'done' : 'wait'" style="margin-left:auto;">
                {{ o.status === 'completed' ? '已完成' : '待结果' }}
              </span>
            </div>
            <div class="order-row-date">{{ o.createdAt }}</div>
          </div>
          <div v-if="patientOrders.length === 0" class="empty-hint">本次就诊尚未开单</div>
        </div>
      </div>

      <!-- Confirm action -->
      <div class="confirm-bar">
        <div class="confirm-info">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="16" height="16"><circle cx="10" cy="10" r="7"/><path d="M7 10l2 2 4-4"/></svg>
          <span>确认后患者状态将标记为"已完成"</span>
        </div>
        <div class="confirm-actions">
          <button class="btn btn-secondary" @click="$router.push('/patient-list')">返回患者列表</button>
          <button class="btn btn-primary" @click="confirmVisit" :disabled="confirmed">
            <span v-if="confirmed">✓ 已确认</span>
            <span v-else>确认完成就诊</span>
          </button>
        </div>
      </div>
    </template>

    <Teleport to="body">
      <div class="toast" :class="[toastClass, toastVisible ? 'show' : '']" role="alert">{{ toastMsg }}</div>
    </Teleport>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { mockPatients, mockOrders } from '@/data/mockData'

const selectedPatientId = ref(1)
const confirmed = ref(false)
const toastVisible = ref(false)
const toastMsg = ref('')
const toastClass = ref('info')

const activePatients = computed(() =>
  mockPatients.filter(p => p.status === 'wait' || p.status === 'treating')
)

const currentPatient = computed(() =>
  mockPatients.find(p => p.id === selectedPatientId.value)
)

const statusText = computed(() => {
  if (!currentPatient.value) return ''
  const map = { wait: '待诊', treating: '就诊中', done: '已完成' }
  return map[currentPatient.value.status] || ''
})

const patientOrders = computed(() =>
  mockOrders.filter(o => o.patientId === selectedPatientId.value)
)

const diagnosis = computed(() => {
  const orders = patientOrders.value
  if (orders.length === 0) return '—'
  // Mock diagnosis based on patient
  const diagnoses = {
    1: '疑似脑出血？蛛网膜下腔出血待排',
    2: '右侧肢体麻木待查',
    5: '脑梗死急性期？',
    7: '行走不稳原因待查',
  }
  return diagnoses[selectedPatientId.value] || '待确定'
})

function onPatientChange() {
  confirmed.value = false
}

function showToast(msg, type) {
  toastMsg.value = msg
  toastClass.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}

function confirmVisit() {
  if (confirmed.value) return
  // In real app: update patient status to 'done'
  confirmed.value = true
  showToast('就诊已完成！患者状态已更新', 'success')
}
</script>

<style scoped>
.patient-select-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; }
.select-label { font: 500 13px/1 var(--font-body); color: var(--fg); white-space: nowrap; }
.patient-select { flex: 1; padding: 8px 12px; font-size: 13px; }
.mb-md { margin-bottom: 16px; }
.grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.detail-row { display: flex; padding: 8px 0; border-bottom: 1px solid var(--border); }
.detail-row.no-border { border-bottom: 0; }
.detail-label { width: 80px; font: 400 12px/1.4 var(--font-body); color: var(--muted); flex-shrink: 0; }
.detail-value { font: 400 13px/1.4 var(--font-body); color: var(--fg); }
.text-danger { color: var(--danger); }
.card-list-body { padding: 0 20px; }
.order-row { padding: 10px 0; border-bottom: 1px solid var(--border); }
.order-row.no-border { border-bottom: 0; }
.order-row-header { display: flex; align-items: center; gap: 8px; font-size: 13px; }
.order-row-date { font: 400 11px/1 var(--font-body); color: var(--muted); margin-top: 4px; }
.empty-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 16px 0; text-align: center; }
.confirm-bar { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); padding: 16px 20px; display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px; }
.confirm-info { display: flex; align-items: center; gap: 8px; font: 400 13px/1 var(--font-body); color: var(--muted); }
.confirm-actions { display: flex; gap: 8px; }
</style>
