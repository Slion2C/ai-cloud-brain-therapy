<template>
  <div>
    <div class="content-header fade-in">
      <h2>检查结果录入</h2>
      <p>根据检查申请录入结果摘要、异常指标和医生解读。</p>
    </div>

    <div v-if="error" class="alert alert-danger mb-md" role="alert">
      <span>!</span><span>{{ error }}</span>
    </div>
    <div v-if="success" class="alert alert-info mb-md" role="status">
      <span>i</span><span>{{ success }}</span>
    </div>

    <div v-if="loading" class="section-card state-box">
      <span class="spinner" aria-hidden="true"></span>
      <h3>正在加载检查申请...</h3>
    </div>

    <div v-else-if="!orderId" class="section-card state-box">
      <h3>缺少检查申请</h3>
      <p>请从检查申请处理页面选择一条申请进入结果录入。</p>
      <router-link class="btn btn-primary" to="/exam-orders">返回检查申请处理</router-link>
    </div>

    <template v-else-if="order">
      <section class="section-card order-card">
        <div class="section-title">申请信息</div>
        <div class="info-grid">
          <div><span>患者</span><strong>{{ order.patientName }} {{ order.gender || '' }} {{ order.age ? `· ${order.age} 岁` : '' }}</strong></div>
          <div><span>申请单号</span><strong>{{ order.orderNo }}</strong></div>
          <div><span>检查项目</span><strong>{{ order.itemName }}</strong></div>
          <div><span>项目类型</span><strong>{{ order.category || '-' }}</strong></div>
          <div><span>申请科室</span><strong>{{ order.departmentName || '-' }}</strong></div>
          <div><span>开单医生</span><strong>{{ order.applyDoctorName || '-' }}</strong></div>
          <div><span>临床诊断</span><strong>{{ order.clinicalDiagnosis || '-' }}</strong></div>
          <div><span>申请目的</span><strong>{{ order.purpose || '-' }}</strong></div>
          <div><span>当前状态</span><strong>{{ statusLabel(order.status) }}</strong></div>
          <div><span>开单时间</span><strong>{{ formatTime(order.createdAt) }}</strong></div>
        </div>
        <p v-if="order.remark" class="remark">备注：{{ order.remark }}</p>
      </section>

      <section class="section-card">
        <div class="section-title">检查结果</div>
        <form class="result-form" @submit.prevent="submitResult">
          <label>
            <span>结果摘要 *</span>
            <textarea v-model.trim="form.summary" rows="4" :disabled="readonly" placeholder="例如：胸部 CT 未见明显异常。"></textarea>
          </label>
          <label>
            <span>异常指标</span>
            <textarea v-model.trim="form.abnormalFlags" rows="3" :disabled="readonly" placeholder="例如：未见明显异常，或记录异常部位、指标。"></textarea>
          </label>
          <label>
            <span>医生解读 *</span>
            <textarea v-model.trim="form.doctorInterpretation" rows="4" :disabled="readonly" placeholder="结合临床症状给出检查解读。"></textarea>
          </label>
          <label>
            <span>AI 辅助解释</span>
            <textarea v-model.trim="form.aiInterpretation" rows="4" :disabled="readonly" placeholder="可点击下方按钮生成 AI 辅助解释，医生可继续编辑。"></textarea>
          </label>
          <label>
            <span>备注</span>
            <input v-model.trim="form.remark" :disabled="readonly" placeholder="例如：检查完成" />
          </label>
          <div v-if="aiStatus" class="ai-status" :class="{ error: aiStatusType === 'error' }">{{ aiStatus }}</div>
          <div class="form-actions">
            <router-link class="btn btn-secondary" to="/exam-orders">返回检查申请处理</router-link>
            <button v-if="!readonly" class="btn" type="button" :disabled="interpreting" @click="generateInterpretation">
              {{ interpreting ? '生成中...' : '生成 AI 解读' }}
            </button>
            <button v-if="!readonly" class="btn btn-primary" type="submit" :disabled="submitting">
              {{ submitting ? '提交中...' : '提交检查结果' }}
            </button>
            <span v-else class="done-label">该申请已完成，结果不可重复录入。</span>
          </div>
        </form>
      </section>
    </template>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
const { completeExamOrder, fetchExamDoctorOrderDetail, interpretExamResult } = useDoctorOrder()

const route = useRoute()
const router = useRouter()
const orderId = computed(() => route.query.orderId || '')
const order = ref(null)
const loading = ref(false)
const submitting = ref(false)
const interpreting = ref(false)
const error = ref('')
const success = ref('')
const aiStatus = ref('')
const aiStatusType = ref('')
const form = reactive({
  summary: '',
  abnormalFlags: '',
  doctorInterpretation: '',
  aiInterpretation: '',
  remark: '检查完成',
})

const readonly = computed(() => order.value?.status === 'COMPLETED' || order.value?.status === 'CANCELLED')

async function loadDetail() {
  if (!orderId.value) return
  loading.value = true
  error.value = ''
  try {
    order.value = await fetchExamDoctorOrderDetail(orderId.value)
  } catch (err) {
    error.value = err.message || '检查申请加载失败'
  } finally {
    loading.value = false
  }
}

function validateForAi() {
  if (!form.summary) {
    error.value = '请先填写检查结果摘要'
    return false
  }
  if (!form.doctorInterpretation) {
    error.value = '请先填写医生解读'
    return false
  }
  return true
}

async function generateInterpretation() {
  error.value = ''
  aiStatus.value = ''
  aiStatusType.value = ''
  if (!validateForAi()) return
  interpreting.value = true
  try {
    const result = await interpretExamResult({
      orderId: Number(orderId.value),
      summary: form.summary,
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
  error.value = ''
  success.value = ''
  if (!form.summary) {
    error.value = '请填写检查结果摘要'
    return
  }
  if (!form.doctorInterpretation) {
    error.value = '请填写医生解读'
    return
  }
  submitting.value = true
  try {
    await completeExamOrder({
      orderId: Number(orderId.value),
      summary: form.summary,
      abnormalFlags: form.abnormalFlags,
      doctorInterpretation: form.doctorInterpretation,
      aiInterpretation: form.aiInterpretation,
      remark: form.remark,
    })
    success.value = '检查结果已保存，申请状态已更新为已完成。'
    await loadDetail()
    window.setTimeout(() => router.push('/exam-orders'), 700)
  } catch (err) {
    error.value = err.message || '检查结果保存失败'
  } finally {
    submitting.value = false
  }
}

function statusLabel(status) {
  return {
    PENDING: '待开始',
    PROCESSING: '检查中',
    COMPLETED: '已完成',
    CANCELLED: '已取消',
  }[status] || status || '-'
}

function formatTime(value) {
  if (!value) return '-'
  const d = new Date(value)
  return `${d.getMonth() + 1}/${d.getDate()} ${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}

onMounted(loadDetail)
</script>

<style scoped>
.order-card { margin-bottom: 18px; }
.info-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 28px; padding: 16px 20px; }
.info-grid div { display: flex; justify-content: space-between; gap: 16px; padding: 10px 0; border-bottom: 1px solid var(--border); }
.info-grid span { color: var(--muted); }
.info-grid strong { text-align: right; font-weight: 600; }
.remark { margin: 0; padding: 0 20px 16px; color: var(--muted); }
.result-form { padding: 18px 20px 20px; display: grid; gap: 14px; }
.result-form label { display: grid; gap: 8px; font: 500 13px/1.4 var(--font-body); }
.result-form textarea, .result-form input { width: 100%; }
.form-actions { display: flex; justify-content: center; align-items: center; gap: 12px; padding-top: 8px; flex-wrap: wrap; }
.done-label { color: var(--muted); font: 400 13px/1.4 var(--font-body); }
.ai-status { color: var(--accent); font-size: 13px; }
.ai-status.error { color: #dc2626; }
@media (max-width: 760px) {
  .info-grid { grid-template-columns: 1fr; }
  .form-actions { flex-direction: column; align-items: stretch; }
}
</style>
