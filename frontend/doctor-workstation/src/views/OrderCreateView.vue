<template>
  <div>
    <div class="section-card mb-md">
      <div class="create-bar">
        <div class="create-avatar">{{ currentPatient?.patientName?.[0] || '患' }}</div>
        <div class="create-info">
          <div class="create-name">{{ currentPatient?.patientName || '--' }} <span class="create-meta">{{ currentPatient?.gender }} · {{ currentPatient?.age }} 岁</span></div>
          <div class="create-complaint">主诉: {{ currentPatient?.chiefComplaint || '' }}</div>
        </div>
      </div>
    </div>

    <div class="section-card">
      <div class="section-title">检查/检验申请</div>
      <div class="section-body">
        <div class="exam-section">
          <div class="exam-group">
            <h4 class="exam-group-title">检验项目</h4>
            <div v-for="item in labItems" :key="item.itemId" class="exam-checkbox">
              <label>
                <input type="checkbox" :value="item.itemId" v-model="selectedLab" />
                {{ item.itemName }}
              </label>
            </div>
          </div>
          <div class="exam-group">
            <h4 class="exam-group-title">影像项目</h4>
            <div v-for="item in examItems" :key="item.itemId" class="exam-checkbox">
              <label>
                <input type="checkbox" :value="item.itemId" v-model="selectedImaging" />
                {{ item.itemName }}
              </label>
            </div>
          </div>
        </div>
        <div class="form-group" style="margin-top:16px;">
          <label>备注</label>
          <input type="text" class="form-control" v-model="notes" placeholder="检查目的或注意事项" />
        </div>
      </div>
      <div class="form-footer">
        <button class="btn btn-secondary" @click="$router.back()">取消</button>
        <button class="btn btn-primary" @click="submitOrder" :disabled="selectedLab.length === 0 && selectedImaging.length === 0">
          {{ submitting ? '提交中...' : '确认开单' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import { useDoctorPatient } from '@/composables/useDoctorPatient'

const route = useRoute()
const router = useRouter()

const { fetchExamItems, fetchLabItems, createExamOrder, createLabOrder } = useDoctorOrder()
const { fetchDoctorPatientQueue } = useDoctorPatient()

const selectedLab = ref([])
const selectedImaging = ref([])
const notes = ref('')
const submitting = ref(false)
const labItems = ref([])
const examItems = ref([])
const queuePatients = ref([])

const patientId = computed(() => Number(route.query.patientId) || 0)
const currentPatient = computed(() =>
  queuePatients.value.find(p => p.patientId === patientId.value) || queuePatients.value[0] || null
)

onMounted(async () => {
  try {
    const [labs, exams, queue] = await Promise.all([
      fetchLabItems(),
      fetchExamItems(),
      fetchDoctorPatientQueue(),
    ])
    labItems.value = labs.filter(l => l.enabled !== false)
    examItems.value = exams.filter(e => e.enabled !== false)
    queuePatients.value = queue
  } catch (e) {
    console.error('Failed to load order data', e)
  }
})

async function submitOrder() {
  if (selectedLab.value.length === 0 && selectedImaging.value.length === 0) return
  submitting.value = true
  try {
    const regId = currentPatient.value?.registrationId || Number(route.query.registrationId) || 0
    const pid = patientId.value || currentPatient.value?.patientId || 0
    const clinicalDiagnosis = currentPatient.value?.chiefComplaint || ''

    const promises = []
    if (selectedLab.value.length > 0 && pid) {
      promises.push(createLabOrder({
        registrationId: regId,
        patientId: pid,
        itemIds: selectedLab.value,
        clinicalDiagnosis,
        purpose: notes.value || '常规检查',
        remark: notes.value || undefined,
      }))
    }
    if (selectedImaging.value.length > 0 && pid) {
      promises.push(createExamOrder({
        registrationId: regId,
        patientId: pid,
        itemIds: selectedImaging.value,
        clinicalDiagnosis,
        purpose: notes.value || '常规检查',
        remark: notes.value || undefined,
      }))
    }
    await Promise.all(promises)
    router.push('/orders')
  } catch (e) {
    console.error('Failed to submit order', e)
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.create-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; }
.create-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.create-info { flex: 1; min-width: 0; }
.create-name { font: 600 14px/1 var(--font-body); display: flex; align-items: center; flex-wrap: wrap; gap: 4px; }
.create-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.create-complaint { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 3px; }
.exam-section { display: grid; grid-template-columns: 1fr 1fr; gap: 20px; }
.exam-group-title { font: 600 13px/1 var(--font-body); color: var(--fg); margin-bottom: 10px; padding-bottom: 6px; border-bottom: 1px solid var(--border); }
.exam-checkbox { margin-bottom: 6px; }
.exam-checkbox label { display: flex; align-items: center; gap: 6px; font: 400 13px/1.4 var(--font-body); cursor: pointer; }
.form-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; gap: 10px; justify-content: flex-end; }
</style>
