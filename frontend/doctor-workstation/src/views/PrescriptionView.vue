<template>
  <div>
    <div class="content-header fade-in">
      <h2>处方开具</h2>
      <p>录入处方明细，提交后进行 AI / 规则审核</p>
    </div>

    <div v-if="loading" class="state-box">
      <div class="spinner"></div>
      <h3>正在加载患者信息...</h3>
    </div>

    <div v-else-if="error" class="state-box">
      <h3>无法开具处方</h3>
      <p>{{ error }}</p>
      <router-link to="/patient-list" class="btn btn-primary">返回患者列表</router-link>
    </div>

    <template v-else>
      <div class="section-card mb-md">
        <div class="patient-context-bar">
          <div class="patient-context-avatar">{{ patient.name?.[0] || '患' }}</div>
          <div class="patient-context-info">
            <div class="patient-context-name">
              {{ patient.name }}
              <span class="patient-context-meta">{{ patient.gender || '未知' }} · {{ patient.age ?? '-' }} 岁 · 排队号 {{ registration.queueNo || '-' }}</span>
            </div>
            <div class="patient-context-tags">
              主诉：{{ registration.symptomDescription || '暂无主诉' }}
              <span v-if="patient.allergyHistory" class="badge badge-danger">过敏：{{ patient.allergyHistory }}</span>
            </div>
          </div>
          <router-link :to="`/patient-detail?registrationId=${registration.registrationId}`" class="btn btn-sm btn-outline">患者详情</router-link>
        </div>
      </div>

      <div v-if="validationErrors.length" class="alert alert-danger mb-md" role="alert">
        <span>!</span>
        <div>
          <div v-for="err in validationErrors" :key="err">{{ err }}</div>
        </div>
      </div>

      <div class="section-card mb-md">
        <div class="section-title">诊断信息</div>
        <div class="section-body">
          <div class="form-group">
            <label class="required" for="diagnosis">诊断</label>
            <textarea id="diagnosis" v-model="diagnosis" class="form-control" rows="2" placeholder="请输入本次处方对应诊断"></textarea>
          </div>
        </div>
      </div>

      <div class="section-card">
        <div class="section-title">处方明细</div>
        <div class="section-body" id="drug-list">
          <div v-for="(drug, idx) in drugs" :key="idx" class="drug-entry">
            <button type="button" class="drug-remove" @click="removeDrug(idx)" :aria-label="`删除第 ${idx + 1} 项药品`">×</button>
            <div class="form-row">
              <div class="form-group">
                <label class="required" :for="`drug-name-${idx}`">药品名称</label>
                <input :id="`drug-name-${idx}`" v-model="drug.drugName" type="text" class="form-control" placeholder="输入药品名称" />
              </div>
              <div class="form-group">
                <label class="required" :for="`drug-spec-${idx}`">规格</label>
                <input :id="`drug-spec-${idx}`" v-model="drug.specification" type="text" class="form-control" placeholder="如 100mg*30片" />
              </div>
            </div>
            <div class="form-row-3">
              <div class="form-group">
                <label class="required" :for="`drug-dosage-${idx}`">用量</label>
                <input :id="`drug-dosage-${idx}`" v-model="drug.dosage" type="text" class="form-control" placeholder="如 100mg" />
              </div>
              <div class="form-group">
                <label class="required" :for="`drug-frequency-${idx}`">频次</label>
                <select :id="`drug-frequency-${idx}`" v-model="drug.frequency" class="form-control">
                  <option>每日 1 次</option>
                  <option>每日 2 次</option>
                  <option>每日 3 次</option>
                  <option>每 6 小时 1 次</option>
                  <option>每 8 小时 1 次</option>
                  <option>必要时</option>
                </select>
              </div>
              <div class="form-group">
                <label class="required" :for="`drug-usage-${idx}`">用法</label>
                <select :id="`drug-usage-${idx}`" v-model="drug.usageMethod" class="form-control">
                  <option>口服</option>
                  <option>静脉滴注</option>
                  <option>静脉注射</option>
                  <option>肌肉注射</option>
                  <option>外用</option>
                </select>
              </div>
            </div>
            <div class="form-row">
              <div class="form-group">
                <label class="required" :for="`drug-quantity-${idx}`">数量</label>
                <input :id="`drug-quantity-${idx}`" v-model="drug.quantity" type="number" class="form-control" min="1" step="1" />
              </div>
              <div class="form-group">
                <label :for="`drug-notes-${idx}`">注意事项</label>
                <input :id="`drug-notes-${idx}`" v-model="drug.notes" type="text" class="form-control" placeholder="用药注意事项" />
              </div>
            </div>
          </div>
          <div class="add-drug-wrap">
            <button type="button" class="btn btn-ghost btn-sm" @click="addDrug">+ 添加药品</button>
          </div>
        </div>
        <div class="rx-footer">
          <div class="rx-count">共 <span>{{ drugs.length }}</span> 种药品</div>
          <div class="rx-actions">
            <router-link :to="`/patient-detail?registrationId=${registration.registrationId}`" class="btn btn-secondary">返回详情</router-link>
            <button type="button" class="btn btn-primary" :disabled="submitting" @click="submitPrescription">
              <span v-if="submitting" class="spinner spinner-sm" aria-hidden="true"></span>
              {{ submitting ? '审核中...' : '提交并触发 AI 审核' }}
            </button>
          </div>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorPrescription } from '@/composables/useDoctorPrescription'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
const { checkPrescription } = useDoctorPrescription()
const { fetchDoctorPatientDetail, getCurrentPatientContext, saveCurrentPatientContext } = useDoctorPatient()

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const submitting = ref(false)
const error = ref('')
const validationErrors = ref([])
const detail = ref({})
const diagnosis = ref('')
const drugs = ref([
  {
    drugName: '阿司匹林肠溶片',
    specification: '100mg*30片',
    dosage: '100mg',
    frequency: '每日 1 次',
    usageMethod: '口服',
    quantity: '1',
    notes: '饭后服用',
  },
])

const patient = computed(() => detail.value.patient || {})
const registration = computed(() => detail.value.registration || {})

onMounted(loadDetail)

async function loadDetail() {
  let registrationId = route.query.registrationId
  if (!registrationId) {
    const context = getCurrentPatientContext()
    if (context?.registrationId && context?.patientId) {
      registrationId = context.registrationId
      router.replace(`/prescription?registrationId=${context.registrationId}&patientId=${context.patientId}`)
    } else {
    error.value = '缺少 registrationId，请从患者详情页进入处方开具。'
    loading.value = false
    return
    }
  }
  try {
    detail.value = await fetchDoctorPatientDetail(registrationId)
    saveCurrentPatientContext({
      registrationId: registration.value.registrationId,
      patientId: patient.value.patientId,
      patientName: patient.value.name,
      registrationNo: registration.value.registrationNo,
    })
    if (!route.query.patientId && patient.value.patientId) {
      router.replace(`/prescription?registrationId=${registration.value.registrationId}&patientId=${patient.value.patientId}`)
    }
    diagnosis.value = detail.value.triageResult?.recommendedDepartment?.name
      ? `${detail.value.triageResult.recommendedDepartment.name}相关症状待查`
      : '待明确诊断'
  } catch (err) {
    error.value = err.message || '患者信息加载失败'
  } finally {
    loading.value = false
  }
}

function addDrug() {
  drugs.value.push({
    drugName: '',
    specification: '',
    dosage: '',
    frequency: '每日 1 次',
    usageMethod: '口服',
    quantity: '1',
    notes: '',
  })
}

function removeDrug(idx) {
  if (drugs.value.length <= 1) {
    validationErrors.value = ['至少保留一种药品']
    return
  }
  drugs.value.splice(idx, 1)
}

function validate() {
  const errors = []
  if (!diagnosis.value.trim()) errors.push('请填写诊断')
  drugs.value.forEach((drug, index) => {
    const prefix = `第 ${index + 1} 项`
    if (!drug.drugName.trim()) errors.push(`${prefix}药品名称不能为空`)
    if (!drug.specification.trim()) errors.push(`${prefix}规格不能为空`)
    if (!drug.dosage.trim()) errors.push(`${prefix}用量不能为空`)
    if (!drug.frequency.trim()) errors.push(`${prefix}频次不能为空`)
    if (!drug.usageMethod.trim()) errors.push(`${prefix}用法不能为空`)
    if (!drug.quantity || Number(drug.quantity) < 1) errors.push(`${prefix}数量无效`)
  })
  validationErrors.value = errors
  return errors.length === 0
}

async function submitPrescription() {
  if (!validate()) return
  submitting.value = true
  try {
    const payload = {
      registrationId: registration.value.registrationId,
      patientId: patient.value.patientId,
      diagnosis: diagnosis.value,
      items: drugs.value,
    }
    const review = await checkPrescription(payload)
    sessionStorage.setItem('pendingPrescriptionDraft', JSON.stringify(payload))
    sessionStorage.setItem('pendingPrescriptionReview', JSON.stringify(review))
    router.push(`/prescription-review?registrationId=${registration.value.registrationId}&patientId=${patient.value.patientId}`)
  } catch (err) {
    validationErrors.value = [err.message || '处方审核失败']
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.patient-context-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; flex-wrap: wrap; }
.patient-context-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.patient-context-info { flex: 1; min-width: 0; }
.patient-context-name { font: 600 14px/1 var(--font-body); display: flex; align-items: center; flex-wrap: wrap; gap: 6px; }
.patient-context-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.patient-context-tags { font: 400 12px/1.5 var(--font-body); color: var(--muted); margin-top: 3px; display: flex; gap: 6px; flex-wrap: wrap; }
.drug-entry { background: oklch(98% 0.005 160); border: 1px solid var(--border); border-radius: 8px; padding: 16px; margin-bottom: 10px; position: relative; }
.drug-remove { position: absolute; top: 8px; right: 8px; width: 24px; height: 24px; border: 0; background: transparent; cursor: pointer; color: var(--muted); border-radius: 50%; display: grid; place-items: center; font-size: 16px; }
.drug-remove:hover { background: var(--danger-soft); color: var(--danger); }
.add-drug-wrap { padding: 2px 0; }
.rx-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; }
.rx-count { font: 400 12px/1 var(--font-body); color: var(--muted); }
.rx-actions { display: flex; gap: 8px; align-items: center; }
</style>
