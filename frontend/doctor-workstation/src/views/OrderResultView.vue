<template>
  <div>
    <div class="section-card mb-md">
      <div style="display:flex;align-items:center;gap:12px;padding:14px 20px;">
        <div class="result-avatar">{{ (order?.patientName || '?')[0] }}</div>
        <div>
          <div style="font:600 14px/1 var(--font-body);">{{ order?.patientName || '未知' }} <span style="font:400 12px/1 var(--font-body);color:var(--muted);margin-left:8px;">{{ order?.examItemName || order?.labItemName || order?.category }} · {{ orderType === 'lab' ? '检验科' : '影像科' }}</span></div>
          <div style="font:400 12px/1 var(--font-body);color:var(--muted);margin-top:4px;">开单时间: {{ order?.createdAt }}</div>
        </div>
      </div>
    </div>

    <div class="section-card">
      <div class="section-title">检查结果录入</div>
      <div class="section-body">
        <div class="form-group">
          <label class="required">检查结果 / 报告</label>
          <textarea class="form-control" v-model="result" placeholder="请输入检查结果或诊断报告..." rows="6"></textarea>
        </div>
        <div class="form-group">
          <label>附件（可选）</label>
          <input type="text" class="form-control" v-model="attachment" placeholder="附件路径或 URL" />
        </div>
      </div>
      <div class="form-footer">
        <button class="btn btn-secondary" @click="$router.push('/orders')">取消</button>
        <button class="btn btn-primary" @click="submitResult" :disabled="!result.trim()">
          {{ submitting ? '提交中...' : '提交结果' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import type { ExamDoctorOrderDetail, LabDoctorOrderDetail } from '@/types'

const route = useRoute()
const router = useRouter()
const { fetchExamDoctorOrderDetail, fetchLabDoctorOrderDetail, completeExamOrder, completeLabOrder } = useDoctorOrder()

const submitting = ref(false)
const result = ref('')
const attachment = ref('')
const order = ref<any>(null)
const orderType = ref<'exam' | 'lab'>('exam')

onMounted(async () => {
  const orderId = route.params.id as string
  let detail: any
  try {
    detail = await fetchExamDoctorOrderDetail(orderId)
    if (detail && detail.orderId) {
      order.value = detail
      orderType.value = 'exam'
      return
    }
  } catch { /* fall through to lab */ }
  try {
    detail = await fetchLabDoctorOrderDetail(orderId)
    if (detail && detail.orderId) {
      order.value = detail
      orderType.value = 'lab'
    }
  } catch { /* ignore */ }
})

async function submitResult() {
  if (!result.value.trim() || !order.value) return
  submitting.value = true
  try {
    const orderId = Number(route.params.id)
    if (orderType.value === 'exam') {
      await completeExamOrder({
        orderId,
        summary: result.value,
        abnormalFlags: '',
        doctorInterpretation: '',
        aiInterpretation: '',
        remark: attachment.value || undefined,
      })
    } else {
      await completeLabOrder({
        orderId,
        resultSummary: result.value,
        abnormalFlags: '',
        doctorInterpretation: '',
        aiInterpretation: '',
        remark: attachment.value || undefined,
      })
    }
    router.push('/orders')
  } catch (e: any) {
    console.error('Submit failed', e)
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.result-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.form-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; gap: 10px; justify-content: flex-end; }
</style>
