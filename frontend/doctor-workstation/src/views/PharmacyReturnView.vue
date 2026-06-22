<template>
  <div>
    <div class="content-header fade-in">
      <h2>药房退药</h2>
      <p>查询已发药处方，填写退药原因后完成退药。</p>
    </div>

    <div class="section-card mb-md">
      <div class="search-bar">
        <label for="return-keyword" class="search-label">查询条件</label>
        <input
          id="return-keyword"
          v-model="keyword"
          type="text"
          class="form-control search-input"
          placeholder="输入门诊号、处方号或患者姓名"
          @keyup.enter="loadList"
        />
        <button class="btn btn-primary" :disabled="loading" @click="loadList">
          {{ loading ? '查询中...' : '查询' }}
        </button>
        <span v-if="prescriptions" class="search-result">共 {{ prescriptions.length }} 张可退药处方</span>
      </div>
    </div>

    <div v-if="error" class="state-box error-box">
      <h3>操作失败</h3>
      <p>{{ error }}</p>
    </div>

    <template v-else-if="prescriptions && prescriptions.length > 0">
      <div v-for="rx in prescriptions" :key="rx.prescriptionId" class="section-card mb-md">
        <div class="rx-order-header">
          <div>
            <strong>{{ rx.patientName }}</strong>
            <span class="rx-order-meta">门诊号 {{ rx.outpatientNo || '-' }}</span>
            <span class="rx-order-meta">处方号 {{ rx.prescriptionNo }}</span>
          </div>
          <span class="status-tag done">{{ rx.statusLabel }}</span>
        </div>
        <div class="drug-list">
          <div v-for="item in rx.items" :key="item.itemId" class="drug-line">
            {{ item.drugName }} · {{ item.specification }} · {{ item.quantity }}
          </div>
        </div>
        <div class="return-form">
          <input v-model="reasons[rx.prescriptionId]" class="form-control" placeholder="退药原因，例如：患者未取药、医生撤回、患者要求退药" />
          <button class="btn btn-primary" :disabled="submittingId === rx.prescriptionId" @click="returnPrescription(rx.prescriptionId)">
            {{ submittingId === rx.prescriptionId ? '退药中...' : '确认退药' }}
          </button>
        </div>
      </div>
    </template>

    <div v-else-if="prescriptions" class="state-box">
      <h3>暂无可退药处方</h3>
      <p>只有已发药处方可以退药。</p>
    </div>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { onMounted, reactive, ref } from 'vue'
import { useDoctorPharmacy } from '@/composables/useDoctorPharmacy'
const { confirmPharmacyReturn, fetchPharmacyReturnList } = useDoctorPharmacy()

const keyword = ref('')
const prescriptions = ref(null)
const loading = ref(false)
const submittingId = ref(null)
const error = ref('')
const reasons = reactive({})

async function loadList() {
  loading.value = true
  error.value = ''
  try {
    prescriptions.value = await fetchPharmacyReturnList(keyword.value.trim())
  } catch (err) {
    error.value = err.message || '可退药处方查询失败'
  } finally {
    loading.value = false
  }
}

async function returnPrescription(prescriptionId) {
  submittingId.value = prescriptionId
  error.value = ''
  try {
    await confirmPharmacyReturn(prescriptionId, reasons[prescriptionId] || '药房确认退药')
    delete reasons[prescriptionId]
    await loadList()
  } catch (err) {
    error.value = err.message || '确认退药失败'
  } finally {
    submittingId.value = null
  }
}

onMounted(loadList)
</script>

<style scoped>
.mb-md { margin-bottom: 16px; }
.search-bar { display: flex; align-items: center; gap: 10px; padding: 14px 20px; flex-wrap: wrap; }
.search-label { font: 500 13px/1 var(--font-body); white-space: nowrap; }
.search-input { flex: 1; min-width: 240px; padding: 8px 12px; font-size: 14px; }
.search-result { font: 400 12px/1 var(--font-body); color: var(--muted); }
.error-box { border-color: var(--danger-soft); }
.rx-order-header { display: flex; justify-content: space-between; align-items: flex-start; padding: 16px 20px; gap: 12px; border-bottom: 1px solid var(--border); }
.rx-order-meta { display: block; margin-top: 5px; font: 400 12px/1.3 var(--font-body); color: var(--muted); }
.drug-list { padding: 12px 20px; border-bottom: 1px solid var(--border); }
.drug-line { padding: 4px 0; font-size: 13px; }
.return-form { display: grid; grid-template-columns: 1fr auto; gap: 10px; padding: 14px 20px; }
</style>
