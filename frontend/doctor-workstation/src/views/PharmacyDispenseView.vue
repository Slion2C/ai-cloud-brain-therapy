<template>
  <div>
    <div class="content-header fade-in">
      <h2>药房发药</h2>
      <p>根据门诊号、处方号或患者姓名查询待发药处方。</p>
    </div>

    <div class="section-card mb-md">
      <div class="search-bar">
        <label for="dispense-keyword" class="search-label">查询条件</label>
        <input
          id="dispense-keyword"
          v-model="keyword"
          type="text"
          class="form-control search-input"
          placeholder="输入门诊号、处方号或患者姓名"
          @keyup.enter="loadList"
        />
        <button class="btn btn-primary" :disabled="loading" @click="loadList">
          {{ loading ? '查询中...' : '查询' }}
        </button>
        <span v-if="prescriptions" class="search-result">共 {{ prescriptions.length }} 张待发药处方</span>
      </div>
    </div>

    <div v-if="error" class="state-box error-box">
      <h3>加载失败</h3>
      <p>{{ error }}</p>
      <button class="btn btn-secondary" @click="loadList">重试</button>
    </div>

    <template v-else-if="prescriptions && prescriptions.length > 0">
      <div v-for="rx in prescriptions" :key="rx.prescriptionId" class="section-card mb-md">
        <div class="rx-order-header">
          <div>
            <strong>{{ rx.patientName }}</strong>
            <span class="rx-order-meta">门诊号 {{ rx.outpatientNo || '-' }}</span>
            <span class="rx-order-meta">处方号 {{ rx.prescriptionNo }}</span>
            <span class="rx-order-meta">{{ rx.departmentName }} · {{ rx.doctorName }}</span>
          </div>
          <span class="status-tag wait">{{ rx.statusLabel }}</span>
        </div>
        <div class="rx-diagnosis">诊断：{{ rx.diagnosis || '-' }}</div>
        <div class="drug-table">
          <div class="drug-row drug-head">
            <span>药品</span>
            <span>用量</span>
            <span>数量</span>
            <span>库存</span>
          </div>
          <div v-for="item in rx.items" :key="item.itemId" class="drug-row">
            <span>{{ item.drugName }} · {{ item.specification }}</span>
            <span>{{ item.dosage }} / {{ item.frequency }} / {{ item.usageMethod }}</span>
            <span>{{ item.quantity }}</span>
            <span :class="item.stockEnough ? 'stock-ok' : 'stock-low'">
              {{ item.stockQuantity ?? 0 }} {{ item.stockEnough ? '充足' : '不足' }}
            </span>
          </div>
        </div>
        <div class="rx-order-actions">
          <button
            class="btn btn-primary"
            :disabled="submittingId === rx.prescriptionId || rx.items.some(item => !item.stockEnough)"
            @click="dispense(rx.prescriptionId)"
          >
            {{ submittingId === rx.prescriptionId ? '发药中...' : '确认发药' }}
          </button>
        </div>
      </div>
    </template>

    <div v-else-if="prescriptions" class="state-box">
      <h3>暂无待发药处方</h3>
      <p>没有匹配的待发药处方，可尝试更换门诊号、处方号或患者姓名。</p>
    </div>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { onMounted, ref } from 'vue'
import { useDoctorPharmacy } from '@/composables/useDoctorPharmacy'
const { confirmPharmacyDispense, fetchPharmacyDispenseList } = useDoctorPharmacy()

const keyword = ref('')
const prescriptions = ref(null)
const loading = ref(false)
const submittingId = ref(null)
const error = ref('')

async function loadList() {
  loading.value = true
  error.value = ''
  try {
    prescriptions.value = await fetchPharmacyDispenseList(keyword.value.trim())
  } catch (err) {
    error.value = err.message || '药房处方查询失败'
  } finally {
    loading.value = false
  }
}

async function dispense(prescriptionId) {
  submittingId.value = prescriptionId
  error.value = ''
  try {
    await confirmPharmacyDispense(prescriptionId)
    await loadList()
  } catch (err) {
    error.value = err.message || '确认发药失败'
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
.rx-diagnosis { padding: 12px 20px; color: var(--text); border-bottom: 1px solid var(--border); }
.drug-table { padding: 8px 20px 0; }
.drug-row { display: grid; grid-template-columns: 2fr 2fr 90px 100px; gap: 12px; padding: 9px 0; border-bottom: 1px solid var(--border); font-size: 13px; }
.drug-head { color: var(--muted); font-weight: 600; }
.stock-ok { color: var(--success); }
.stock-low { color: var(--danger); font-weight: 600; }
.rx-order-actions { display: flex; justify-content: flex-end; padding: 14px 20px; }
</style>
