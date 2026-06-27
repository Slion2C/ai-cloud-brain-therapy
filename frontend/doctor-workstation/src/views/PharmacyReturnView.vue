<template>
  <div>
    <div class="content-header fade-in">
      <h2>药房退药</h2>
      <p>根据门诊号查询已发药处方并退药</p>
    </div>

    <div class="section-card mb-md">
      <div class="search-bar">
        <label for="return-no" class="search-label">门诊号：</label>
        <input id="return-no" type="text" class="form-control search-input" v-model="outpatientNo" placeholder="输入门诊号，如 M20260616001" @keyup.enter="searchPrescriptions" />
        <button class="btn btn-primary" @click="searchPrescriptions">查询</button>
        <span v-if="searchResult" class="search-result">共 {{ searchResult.length }} 条处方</span>
      </div>
    </div>

    <template v-if="searchResult && searchResult.length > 0">
      <div class="patient-summary-bar mb-md">
        <div class="ps-avatar">{{ searchResult[0].patient[0] }}</div>
        <div class="ps-info">
          <strong>{{ searchResult[0].patient }}</strong>
          <span class="ps-meta">门诊号 {{ searchResult[0].outpatientNo }}</span>
        </div>
      </div>

      <div v-for="rx in searchResult" :key="rx.id" class="section-card mb-sm">
        <div class="rx-order-header">
          <div class="rx-order-info">
            <strong>{{ rx.drug }}</strong>
            <span class="rx-order-meta">开单医生: {{ rx.doctor }}</span>
            <span class="rx-order-meta">{{ rx.date }}</span>
          </div>
          <div class="rx-order-status">
            <span class="status-tag" :class="rx.status === 'returned' ? 'done' : 'wait'">{{ rx.status === 'returned' ? '已退药' : '可退药' }}</span>
          </div>
        </div>
        <div v-if="rx.status === 'dispensed'" class="rx-order-actions">
          <button class="btn btn-primary" @click="returnRx(rx.id)">确认退药</button>
        </div>
        <div v-else-if="rx.status === 'returned'" class="rx-order-actions">
          <span class="done-label">✓ 已退药</span>
        </div>
      </div>
    </template>

    <div v-else-if="searchResult && searchResult.length === 0" class="state-box">
      <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><path d="M4 10l3-3 3 3M7 7v8"/><rect x="3" y="4" width="14" height="14" rx="2"/></svg>
      <h3>未找到可退药处方</h3>
      <p>该门诊号暂无已发药处方</p>
    </div>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useDoctorPharmacy } from '@/composables/useDoctorPharmacy'

const { fetchPharmacyReturnList, confirmPharmacyReturn } = useDoctorPharmacy()

const outpatientNo = ref('')
const searchResult = ref(null)

async function searchPrescriptions() {
  if (!outpatientNo.value.trim()) return
  try {
    const data = await fetchPharmacyReturnList({ outpatientNo: outpatientNo.value.trim() })
    searchResult.value = data.map(rx => ({
      id: rx.prescriptionId,
      prescriptionNo: rx.prescriptionNo,
      patient: rx.patientName,
      outpatientNo: outpatientNo.value,
      drug: rx.items?.[0]?.drugName || rx.diagnosis || rx.prescriptionNo,
      status: rx.status === 'DISPENSED' ? 'dispensed' :
              rx.status === 'RETURNED' ? 'returned' : rx.status,
    }))
  } catch (e) {
    console.error('Failed to search returnable prescriptions', e)
    searchResult.value = []
  }
}

async function returnRx(id) {
  try {
    await confirmPharmacyReturn({ prescriptionId: id })
    const rx = searchResult.value.find(r => r.id === id)
    if (rx) rx.status = 'returned'
  } catch (e) {
    console.error('Failed to return prescription', e)
  }
}
</script>

<style scoped>
.mb-md { margin-bottom: 16px; }
.mb-sm { margin-bottom: 8px; }

.search-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; flex-wrap: wrap; }
.search-label { font: 500 13px/1 var(--font-body); white-space: nowrap; }
.search-input { flex: 1; min-width: 200px; padding: 8px 12px; font-size: 14px; }
.search-result { font: 400 12px/1 var(--font-body); color: var(--muted); }

.patient-summary-bar { display: flex; align-items: center; gap: 14px; padding: 14px 20px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-md); }
.ps-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 700 15px/1 var(--font-display); }
.ps-info { flex: 1; }
.ps-info strong { font: 600 15px/1 var(--font-body); display: block; }
.ps-meta { font: 400 12px/1.3 var(--font-body); color: var(--muted); margin-top: 2px; display: block; }

.rx-order-header { display: flex; justify-content: space-between; align-items: center; padding: 14px 20px; flex-wrap: wrap; gap: 6px; }
.rx-order-info { display: flex; align-items: center; gap: 10px; font-size: 13px; flex-wrap: wrap; }
.rx-order-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.rx-order-status { display: flex; align-items: center; gap: 8px; }
.rx-order-actions { padding: 0 20px 14px; }
.done-label { font: 400 12px/1 var(--font-body); color: var(--success); padding: 5px 0; display: inline-block; }
</style>
