<template>
  <div>
    <div class="content-header fade-in">
      <h2>检验结果录入</h2>
      <p>根据检验申请录入检验结果，完成后患者端可查看。</p>
    </div>

    <div v-if="!orderId" class="section-card state-box">
      <h3>缺少检验申请</h3>
      <p>请先从检验申请处理页面选择一条申请。</p>
      <router-link class="btn btn-primary" to="/lab-orders">返回检验申请处理</router-link>
    </div>

    <div v-else-if="loading" class="section-card state-box">
      <h3>正在加载申请信息...</h3>
    </div>

    <div v-else-if="error" class="section-card state-box">
      <h3>加载失败</h3>
      <p>{{ error }}</p>
      <button class="btn btn-primary" @click="loadOrder">重试</button>
    </div>

    <template v-else-if="order">
      <div class="section-card info-card">
        <div class="info-head">
          <div>
            <h3>{{ order.patientName }}</h3>
            <p>{{ order.gender || '-' }} · {{ order.age || '-' }} 岁 · 申请单 {{ order.orderNo }}</p>
          </div>
          <span class="status-tag" :class="statusClass(order.status)">{{ statusLabel(order.status) }}</span>
        </div>
        <div class="info-grid">
          <div><span>检验项目</span><strong>{{ order.itemName }}</strong></div>
          <div><span>样本类型</span><strong>{{ order.sampleType || '-' }}</strong></div>
          <div><span>申请科室</span><strong>{{ order.departmentName || '-' }}</strong></div>
          <div><span>开单医生</span><strong>{{ order.applyDoctorName || '-' }}</strong></div>
          <div><span>临床诊断</span><strong>{{ order.clinicalDiagnosis || '-' }}</strong></div>
          <div><span>申请目的</span><strong>{{ order.purpose || '-' }}</strong></div>
          <div class="wide"><span>备注</span><strong>{{ order.remark || '-' }}</strong></div>
        </div>
      </div>

      <div class="section-card form-card">
        <h3>录入检验结果</h3>
        <p v-if="order.status === 'COMPLETED'" class="hint">该检验申请已完成，仅支持查看申请信息。</p>
        <form v-else @submit.prevent="submitResult">
          <label>
            <span>结果摘要 *</span>
            <textarea v-model.trim="form.resultSummary" rows="4" placeholder="例如：血常规白细胞轻度升高"></textarea>
          </label>
          <label>
            <span>异常指标</span>
            <input v-model.trim="form.abnormalFlags" placeholder="例如：白细胞偏高；无明显异常" />
          </label>
          <label>
            <span>医生解读 *</span>
            <textarea v-model.trim="form.doctorInterpretation" rows="4" placeholder="结合检验结果给出专业解读"></textarea>
          </label>
          <label>
            <span>AI 辅助解释</span>
            <textarea v-model.trim="form.aiInterpretation" rows="4" placeholder="可点击下方按钮生成 AI 辅助解释，医生可继续编辑。"></textarea>
          </label>
          <label>
            <span>备注</span>
            <input v-model.trim="form.remark" placeholder="检验完成" />
          </label>
          <div v-if="aiStatus" class="ai-status" :class="{ error: aiStatusType === 'error' }">{{ aiStatus }}</div>
          <div v-if="submitError" class="error-line">{{ submitError }}</div>
          <div v-if="successMessage" class="success-line">{{ successMessage }}</div>
          <div class="actions">
            <router-link class="btn" to="/lab-orders">返回列表</router-link>
            <button class="btn" type="button" :disabled="interpreting" @click="generateInterpretation">
              {{ interpreting ? '生成中...' : '生成 AI 解读' }}
            </button>
            <button class="btn btn-primary" type="submit" :disabled="submitting">
              {{ submitting ? '提交中...' : '提交检验结果' }}
            </button>
          </div>
        </form>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, reactive, ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
const { completeLabOrder, fetchLabDoctorOrderDetail, interpretLabResult } = useDoctorOrder()

const route = useRoute()
const router = useRouter()

const orderId = computed(() => route.query.orderId || '')
const order = ref(null)
const loading = ref(false)
const error = ref('')
const submitting = ref(false)
const interpreting = ref(false)
const submitError = ref('')
const successMessage = ref('')
const aiStatus = ref('')
const aiStatusType = ref('')

const form = reactive({
  resultSummary: '',
  abnormalFlags: '无明显异常',
  doctorInterpretation: '',
  aiInterpretation: '',
  remark: '检验完成',
})

async function loadOrder() {
  if (!orderId.value) return
  loading.value = true
  error.value = ''
  try {
    order.value = await fetchLabDoctorOrderDetail(orderId.value)
  } catch (err) {
    error.value = err.message || '检验申请加载失败'
  } finally {
    loading.value = false
  }
}

function validateForAi() {
  if (!form.resultSummary) {
    submitError.value = '请先填写结果摘要'
    return false
  }
  if (!form.doctorInterpretation) {
    submitError.value = '请先填写医生解读'
    return false
  }
  return true
}

async function generateInterpretation() {
  submitError.value = ''
  aiStatus.value = ''
  aiStatusType.value = ''
  if (!validateForAi()) return
  interpreting.value = true
  try {
    const result = await interpretLabResult({
      orderId: Number(orderId.value),
      resultSummary: form.resultSummary,
      abnormalFlags: form.abnormalFlags,
      doctorInterpretation: form.doctorInterpretation,
    })
    form.aiInterpretation = result.aiInterpretation
    aiStatus.value = result.mockUsed ? '已生成规则 Mock 辅助解释' : '已生成 AI 辅助解释'
  } catch (err) {
    aiStatusType.value = 'error'
    aiStatus.value = err.message || 'AI 解读生成失败'
  } finally {
    interpreting.value = false
  }
}

async function submitResult() {
  submitError.value = ''
  successMessage.value = ''
  if (!form.resultSummary) {
    submitError.value = '请填写结果摘要'
    return
  }
  if (!form.doctorInterpretation) {
    submitError.value = '请填写医生解读'
    return
  }
  submitting.value = true
  try {
    await completeLabOrder({
      orderId: Number(orderId.value),
      resultSummary: form.resultSummary,
      abnormalFlags: form.abnormalFlags,
      doctorInterpretation: form.doctorInterpretation,
      aiInterpretation: form.aiInterpretation,
      remark: form.remark,
    })
    successMessage.value = '检验结果已提交'
    await loadOrder()
    setTimeout(() => router.push('/lab-orders'), 700)
  } catch (err) {
    submitError.value = err.message || '提交检验结果失败'
  } finally {
    submitting.value = false
  }
}

function statusLabel(status) {
  return {
    PENDING: '待检验',
    PROCESSING: '检验中',
    COMPLETED: '已完成',
    CANCELLED: '已取消',
  }[status] || status || '-'
}

function statusClass(status) {
  return {
    PENDING: 'wait',
    PROCESSING: 'active',
    COMPLETED: 'done',
    CANCELLED: 'cancelled',
  }[status] || 'wait'
}

onMounted(loadOrder)
</script>

<style scoped>
.info-card, .form-card { padding: 24px; margin-bottom: 18px; }
.info-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; padding-bottom: 16px; border-bottom: 1px solid var(--border); }
.info-head h3 { margin: 0 0 4px; }
.info-head p { margin: 0; color: var(--muted); }
.info-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px 28px; padding-top: 18px; }
.info-grid div { border-bottom: 1px solid var(--border); padding-bottom: 10px; }
.info-grid .wide { grid-column: 1 / -1; }
.info-grid span { display: block; font-size: 12px; color: var(--muted); margin-bottom: 4px; }
.info-grid strong { font-size: 14px; font-weight: 600; }
.form-card h3 { margin: 0 0 16px; }
form { display: grid; gap: 16px; }
label span { display: block; margin-bottom: 6px; font-size: 13px; color: var(--muted); }
input, textarea { width: 100%; border: 1px solid var(--border); border-radius: 8px; padding: 10px 12px; font: inherit; resize: vertical; background: var(--surface); }
.actions { display: flex; justify-content: flex-end; gap: 12px; flex-wrap: wrap; }
.error-line { color: #dc2626; font-size: 13px; }
.success-line, .ai-status { color: var(--accent); font-size: 13px; }
.ai-status.error { color: #dc2626; }
.hint { color: var(--muted); }
.status-tag.active { background: #e8f3ff; color: #2563eb; }
.status-tag.cancelled { background: #f3f4f6; color: #6b7280; }
@media (max-width: 720px) {
  .info-grid { grid-template-columns: 1fr; }
}
</style>
