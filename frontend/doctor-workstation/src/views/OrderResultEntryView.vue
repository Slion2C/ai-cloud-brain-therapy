<template>
  <div>
    <!-- 订单信息 -->
    <div class="section-card">
      <div class="order-info-bar">
        <div>
          <h2>{{ order.category }}</h2>
          <div class="order-meta">
            <span>{{ order.id }}</span>
            <span class="sep">·</span>
            <span>{{ patient.name }} · {{ patient.queNo }} 号</span>
            <span class="sep">·</span>
            <span class="badge" :class="order.type === 'lab' ? 'badge-info' : 'badge-accent'">{{ order.type === 'lab' ? '检验' : typeLabel(order.type) }}</span>
          </div>
        </div>
        <span v-if="order.status === 'completed'" class="done-badge">已录入</span>
      </div>
    </div>

    <!-- 结果表单 -->
    <div class="section-card" v-if="order.status === 'pending'">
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
          <div class="field-value">{{ order.result || '—' }}</div>
        </div>
        <div v-if="order.resultFile" class="field">
          <div class="field-label">附件</div>
          <div class="field-value">{{ order.resultFile }}</div>
        </div>
        <div class="field">
          <div class="field-label">完成时间</div>
          <div class="field-value">{{ formatDateTime(order.completedAt) }}</div>
        </div>
      </div>
    </div>

    <Teleport to="body">
      <div class="toast" :class="[toastClass, toastVisible ? 'show' : '']" role="alert" aria-live="polite">{{ toastMsg }}</div>
    </Teleport>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { mockOrders, mockPatients } from '@/data/mockData'

const route = useRoute()
const router = useRouter()

const orderId = route.params.id

const order = computed(() =>
  mockOrders.find(o => o.id === orderId) || { id: orderId, category: '未知项目', type: 'imaging', status: 'pending', result: '', resultFile: null, patientId: 0, notes: '', createdAt: '', completedAt: null }
)

const patient = computed(() =>
  mockPatients.find(p => p.id === order.value.patientId) || { name: '未知患者', queNo: '' }
)

const TYPE_LABELS = { imaging: '影像', functional: '功能', endoscopy: '内镜', procedure: '操作', lab: '检验' }
function typeLabel(t) { return TYPE_LABELS[t] || t }

const resultText = ref(order.value.result || '')
const fileName = ref(order.value.resultFile || '')
const submitting = ref(false)
const toastVisible = ref(false)
const toastMsg = ref('')
const toastClass = ref('info')

function onFileChange(e) {
  const f = e.target.files?.[0]
  if (f) fileName.value = f.name
}

function saveDraft() {
  showToast('结果已暂存', 'info')
}

function submitResult() {
  if (!resultText.value.trim()) return
  submitting.value = true
  setTimeout(() => {
    submitting.value = false
    // 更新 mock 数据
    const o = mockOrders.find(o => o.id === orderId)
    if (o) {
      o.result = resultText.value
      o.resultFile = fileName.value || null
      o.status = 'completed'
      o.completedAt = new Date().toISOString()
    }
    showToast('结果已提交', 'success')
    setTimeout(() => router.back(), 800)
  }, 1000)
}

function showToast(msg, type) {
  toastMsg.value = msg
  toastClass.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 4000)
}

function formatDateTime(iso) {
  if (!iso) return ''
  const d = new Date(iso)
  return `${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}-${String(d.getDate()).padStart(2,'0')} ${String(d.getHours()).padStart(2,'0')}:${String(d.getMinutes()).padStart(2,'0')}`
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

.toast { position: fixed; top: 80px; right: 24px; z-index: 2000; padding: 10px 16px; background: var(--surface); border: 1px solid var(--border); border-radius: 8px; font: 500 13px/1.4 var(--font-body); box-shadow: 0 4px 16px rgba(0,0,0,0.1); opacity: 0; transform: translateY(-8px); transition: opacity 0.2s, transform 0.2s; pointer-events: none; }
.toast.show { opacity: 1; transform: translateY(0); }
.toast.success { border-left: 3px solid var(--success); }
.toast.info { border-left: 3px solid var(--info); }
</style>
