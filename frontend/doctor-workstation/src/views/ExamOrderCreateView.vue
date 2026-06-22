<template>
  <div>
    <div class="content-header fade-in">
      <h2>检查申请</h2>
      <p>为当前接诊患者开立影像、心电、超声等检查申请。</p>
    </div>

    <div v-if="loading" class="section-card state-card">
      <h3>正在加载检查申请信息</h3>
      <p>请稍候。</p>
    </div>

    <div v-else-if="error" class="section-card state-card">
      <h3>加载失败</h3>
      <p>{{ error }}</p>
      <router-link v-if="missingContext" to="/patient-list" class="btn btn-primary">返回患者列表选择患者</router-link>
      <button class="btn btn-secondary" @click="loadData">重试</button>
    </div>

    <template v-else>
      <div class="section-card mb-md">
        <div class="create-bar">
          <div class="create-avatar">{{ patient.name?.[0] || '患' }}</div>
          <div class="create-info">
            <div class="create-name">
              {{ patient.name || '-' }}
              <span class="create-meta">{{ patient.gender || '-' }} · {{ patient.age || '-' }} 岁</span>
            </div>
            <div class="create-complaint">主诉：{{ registration.symptomDescription || '暂无主诉' }}</div>
            <div class="create-complaint">过敏史：{{ patient.allergyHistory || '无' }}</div>
          </div>
          <router-link :to="patientDetailPath" class="btn btn-outline">返回患者详情</router-link>
        </div>
      </div>

      <div class="section-card">
        <div class="section-title">检查项目</div>
        <div class="section-body">
          <div v-if="!items.length" class="empty-hint">暂无可用检查项目</div>
          <div v-else class="exam-grid">
            <label v-for="item in items" :key="item.itemId" class="exam-option">
              <input type="checkbox" :value="item.itemId" v-model="selectedItemIds" />
              <span>
                <strong>{{ item.name }}</strong>
                <small>{{ item.category }} · {{ item.bodyPart || '未标注部位' }} · ￥{{ item.price }}</small>
                <small>{{ item.description }}</small>
              </span>
            </label>
          </div>

          <el-form label-position="top">
            <el-row :gutter="16">
              <el-col :span="12">
                <el-form-item label="临床诊断">
                  <el-input v-model="form.clinicalDiagnosis" placeholder="如：胸闷待查" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="申请目的">
                  <el-input v-model="form.purpose" placeholder="如：进一步明确病因" />
                </el-form-item>
              </el-col>
            </el-row>
            <el-form-item label="备注">
              <el-input v-model="form.remark" type="textarea" :rows="3" placeholder="如：必要时加急，检查前请评估患者状态" />
            </el-form-item>
          </el-form>

          <el-alert v-if="successOrders.length" type="success" show-icon class="mb-md">
            <template #title>
              <strong>检查申请已创建</strong>
              <p>共创建 {{ successOrders.length }} 条申请：</p>
              <span v-for="order in successOrders" :key="order.orderId" class="order-chip">{{ order.orderNo }} · {{ order.itemName }}</span>
              <div class="next-actions" style="margin-top:12px">
                <el-button type="primary" size="small" @click="$router.push(examResultsPath)">查看检查结果回流</el-button>
                <el-button size="small" @click="$router.push(patientDetailPath)">返回患者详情</el-button>
              </div>
            </template>
          </el-alert>
          <el-alert v-if="submitError" type="error" :title="submitError" show-icon closable />
        </div>
        <div class="form-footer" style="display:flex;gap:10px;justify-content:flex-end">
          <el-button @click="$router.back()">取消</el-button>
          <el-button type="primary" @click="submitOrder" :disabled="orderCreated || submitting || selectedItemIds.length === 0" :loading="submitting">
            {{ orderCreated ? '已开单' : '确认开单' }}
          </el-button>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import { useDoctorPatient } from '@/composables/useDoctorPatient'
const { createExamOrder, fetchExamItems } = useDoctorOrder()
const { fetchDoctorPatientDetail } = useDoctorPatient()

const route = useRoute()
const registrationId = computed(() => Number(route.query.registrationId))
const patientId = computed(() => Number(route.query.patientId))

const loading = ref(true)
const error = ref('')
const submitError = ref('')
const submitting = ref(false)
const detail = ref(null)
const items = ref([])
const selectedItemIds = ref([])
const successOrders = ref([])
const form = reactive({
  clinicalDiagnosis: '',
  purpose: '',
  remark: '',
})

const patient = computed(() => detail.value?.patient || {})
const registration = computed(() => detail.value?.registration || {})
const patientDetailPath = computed(() => `/patient-detail?registrationId=${registrationId.value}`)
const examResultsPath = computed(() => `/results/exam?registrationId=${registrationId.value}`)
const missingContext = computed(() => !registrationId.value || !patientId.value)
const orderCreated = computed(() => successOrders.value.length > 0)

onMounted(loadData)

async function loadData() {
  loading.value = true
  error.value = ''
  try {
    if (!registrationId.value || !patientId.value) {
      throw new Error('缺少 registrationId 或 patientId')
    }
    const [patientDetail, itemList] = await Promise.all([
      fetchDoctorPatientDetail(registrationId.value),
      fetchExamItems(),
    ])
    detail.value = patientDetail
    items.value = itemList || []
    form.clinicalDiagnosis = patientDetail?.triageResult?.reason || patientDetail?.registration?.symptomDescription || ''
    form.purpose = '进一步明确病因'
  } catch (err) {
    error.value = err.message || '检查申请信息加载失败'
  } finally {
    loading.value = false
  }
}

async function submitOrder() {
  submitError.value = ''
  successOrders.value = []
  if (!form.clinicalDiagnosis.trim()) {
    submitError.value = '请填写临床诊断'
    return
  }
  submitting.value = true
  try {
    successOrders.value = await createExamOrder({
      registrationId: registrationId.value,
      patientId: patientId.value,
      itemIds: selectedItemIds.value,
      clinicalDiagnosis: form.clinicalDiagnosis,
      purpose: form.purpose,
      remark: form.remark,
    })
    selectedItemIds.value = []
  } catch (err) {
    submitError.value = err.message || '检查申请创建失败'
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.create-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; flex-wrap: wrap; }
.create-avatar { width: 40px; height: 40px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.create-info { flex: 1; min-width: 220px; }
.create-name { font: 600 14px/1 var(--font-body); display: flex; align-items: center; flex-wrap: wrap; gap: 6px; }
.create-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.create-complaint { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin-top: 4px; }
.exam-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 10px; }
.exam-option { display: flex; align-items: flex-start; gap: 8px; padding: 12px; border: 1px solid var(--border); border-radius: 8px; cursor: pointer; background: var(--surface); }
.exam-option:has(input:checked) { border-color: var(--accent); background: var(--accent-soft); }
.exam-option strong { display: block; font: 600 13px/1.3 var(--font-body); }
.exam-option small { display: block; color: var(--muted); font: 400 12px/1.4 var(--font-body); margin-top: 3px; }
.form-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); gap: 12px; margin-top: 18px; }
.form-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; gap: 10px; justify-content: flex-end; }
.success-box, .error-box { margin-top: 14px; padding: 12px; border-radius: 8px; font: 400 13px/1.5 var(--font-body); }
.success-box { background: var(--accent-soft); color: var(--accent); }
.error-box { background: #fff1f2; color: #be123c; }
.order-chip { display: inline-flex; margin: 8px 8px 0 0; padding: 4px 8px; border: 1px solid currentColor; border-radius: 999px; font-size: 12px; }
.next-actions { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 12px; }
.empty-hint { color: var(--muted); text-align: center; padding: 20px; }
</style>
