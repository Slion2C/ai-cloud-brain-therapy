<template>
  <div>
    <!-- 订单信息 -->
    <div class="section-card">
      <div class="order-info-bar">
        <div>
          <h2>{{ order.itemName || order.category || '未知项目' }}</h2>
          <div class="order-meta">
            <span>{{ order.orderNo || order.orderId }}</span>
            <span class="sep">·</span>
            <span>{{ order.patientName || '未知患者' }}</span>
            <span class="sep">·</span>
            <span class="badge" :class="orderType === 'lab' ? 'badge-info' : 'badge-accent'">{{ orderType === 'lab' ? '检验' : '影像' }}</span>
          </div>
        </div>
        <span v-if="order.status === 'COMPLETED'" class="done-badge">已录入</span>
      </div>
    </div>

    <!-- 结果表单 -->
    <div class="section-card" v-if="order.status === 'PENDING'">
      <div class="section-title">录入结果</div>
      <div class="section-body">
        <div class="form-group">
          <label class="required">检查结果</label>
          <textarea v-model="resultText" rows="5" placeholder="请输入检查/检验结果…" class="result-textarea"></textarea>
        </div>
        <div class="form-group">
          <label>附件上传</label>
          <div class="upload-zone">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="20" height="20" aria-hidden="true"><path d="M10 3v10M6 7l4-4 4 4M3 14v2a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-2"/></svg>
            <span class="upload-hint">点击或拖拽上传报告文件（PDF / 图片）</span>
            <input type="file" class="upload-input" accept=".pdf,.jpg,.png,.dcm" @change="onFileChange" />
          </div>
          <span v-if="fileName" class="file-name">{{ fileName }}</span>
        </div>
      </div>
      <div class="rx-footer">
        <span class="rx-count">{{ resultText ? resultText.length : 0 }} 字</span>
        <div class="rx-actions">
          <button type="button" class="btn btn-secondary" @click="saveDraft">暂存</button>
          <button type="button" class="btn btn-primary" :disabled="submitting || !resultText.trim()" @click="submitResult">
            <span v-if="submitting" class="spinner spinner-sm" aria-hidden="true"></span>
            {{ submitting ? '提交中…' : '提交结果' }}
          </button>
        </div>
      </div>
    </div>

    <!-- 已完成：展示结果 -->
    <div class="section-card" v-else>
      <div class="section-title">录入结果</div>
      <div class="section-body">
        <div class="field">
          <div class="field-label">检查结果</div>
          <div class="field-value">结果已录入完成</div>
        </div>
        <div class="field">
          <div class="field-label">状态</div>
          <div class="field-value">{{ order.statusText || '已完成' }}</div>
        </div>
      </div>
    </div>

  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useDoctorOrder } from '@/composables/useDoctorOrder'

const route = useRoute()
const router = useRouter()
const { fetchExamDoctorOrderDetail, fetchLabDoctorOrderDetail, completeExamOrder, completeLabOrder } = useDoctorOrder()

const orderId = route.params.id as string
const order = ref<any>(null)
const orderType = ref<'exam' | 'lab'>('exam')

const resultText = ref('')
const fileName = ref('')
const submitting = ref(false)

async function loadOrder() {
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
}

onMounted(loadOrder)

function onFileChange(e: Event) {
  const input = e.target as HTMLInputElement
  const f = input.files?.[0]
  if (f) fileName.value = f.name
}

function saveDraft() {
  ElMessage.info('结果已暂存')
}

async function submitResult() {
  if (!resultText.value.trim() || !order.value) return
  submitting.value = true
  try {
    const oid = Number(orderId)
    if (orderType.value === 'exam') {
      await completeExamOrder({
        orderId: oid,
        summary: resultText.value,
        abnormalFlags: '',
        doctorInterpretation: '',
        aiInterpretation: '',
        remark: fileName.value || undefined,
      })
    } else {
      await completeLabOrder({
        orderId: oid,
        resultSummary: resultText.value,
        abnormalFlags: '',
        doctorInterpretation: '',
        aiInterpretation: '',
        remark: fileName.value || undefined,
      })
    }
    ElMessage.success('结果已提交')
    setTimeout(() => router.back(), 800)
  } catch (e: any) {
    ElMessage.error(e.message || '提交失败')
  } finally {
    submitting.value = false
  }
}

</script>

<style scoped>
.order-info-bar { display: flex; justify-content: space-between; align-items: flex-start; padding: 18px 22px; gap: 12px; }
.order-info-bar h2 { font: 600 18px/1.3 var(--font-display); margin: 0 0 6px; }
.order-meta { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; font: 400 12px/1.3 var(--font-body); color: var(--muted); }
.sep { color: var(--border); }
.done-badge { font: 500 12px/1 var(--font-body); color: var(--success); background: var(--success-soft); padding: 4px 12px; border-radius: 999px; flex-shrink: 0; }

.section-body { padding: 16px 22px; display: flex; flex-direction: column; gap: 16px; }

.form-group { display: flex; flex-direction: column; gap: 6px; }
.form-group label { font: 500 12px/1.3 var(--font-body); }
.result-textarea { width: 100%; padding: 10px 12px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.6 var(--font-body); resize: vertical; outline: none; background: var(--bg); min-height: 120px; }
.result-textarea:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }

.upload-zone { display: flex; flex-direction: column; align-items: center; gap: 8px; padding: 28px 20px; border: 1px dashed var(--border); border-radius: 8px; background: var(--bg); position: relative; cursor: pointer; transition: border-color 0.15s, background 0.15s; }
.upload-zone:hover { border-color: var(--accent); background: var(--accent-soft); }
.upload-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); }
.upload-input { position: absolute; inset: 0; opacity: 0; cursor: pointer; }
.file-name { font: 400 12px/1 var(--font-mono); color: var(--accent); }

.rx-footer { padding: 14px 22px; border-top: 1px solid var(--border); display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; }
.rx-count { font: 400 12px/1 var(--font-mono); color: var(--muted); }
.rx-actions { display: flex; gap: 8px; align-items: center; }

.field { display: flex; flex-direction: column; gap: 4px; }
.field-label { font: 500 12px/1.3 var(--font-body); color: var(--muted); }
.field-value { font: 400 13px/1.6 var(--font-body); color: var(--fg); white-space: pre-wrap; }

</style>
