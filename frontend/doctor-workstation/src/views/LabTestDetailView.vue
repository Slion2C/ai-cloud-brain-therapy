<template>
  <div>
    <div class="content-header fade-in">
      <h2>检验详情</h2>
      <p>查看检验项目完整信息</p>
    </div>

    <div v-if="!order" class="state-box">
      <svg viewBox="0 0 24 24" width="36" height="36" fill="none" stroke="var(--muted)" stroke-width="1.5"><circle cx="12" cy="12" r="9"/><path d="M12 8v5"/><path d="M12 16v.5"/></svg>
      <h3>未找到检验记录</h3>
      <router-link to="/lab-test-manage" class="btn btn-primary mt-md">返回检验管理</router-link>
    </div>

    <template v-else>
      <div class="section-card mb-md">
        <div class="detail-header">
          <div class="detail-avatar">{{ order.patientName?.[0] || '患' }}</div>
          <div class="detail-info">
            <h3>{{ order.patientName }}</h3>
            <p class="detail-meta">{{ order.departmentName }}</p>
          </div>
          <router-link to="/lab-test-manage" class="btn btn-secondary btn-sm">返回列表</router-link>
        </div>
      </div>

      <div class="grid-2 mb-md">
        <div class="section-card">
          <div class="section-title">检验信息</div>
          <div class="section-body">
            <div class="detail-row"><span class="detail-label">项目名称</span><span class="detail-value"><strong>{{ order.itemName }}</strong></span></div>
            <div class="detail-row"><span class="detail-label">类型</span><span class="detail-value"><span class="badge badge-info">检验</span></span></div>
            <div class="detail-row"><span class="detail-label">开单时间</span><span class="detail-value">—</span></div>
            <div class="detail-row no-border"><span class="detail-label">状态</span><span class="detail-value"><span class="status-tag" :class="labStatusClass(order.status)">{{ labStatusLabel(order.status) }}</span></span></div>
          </div>
        </div>

        <div class="section-card">
          <div class="section-title">检验结果</div>
          <div class="section-body">
            <div v-if="order.status === 'COMPLETED'" class="result-display">
              <p>已完成</p>
            </div>
            <div v-else class="result-empty">
              <p>尚未录入结果</p>
            </div>
            <div class="detail-row no-border" style="margin-top:12px;">
              <span class="detail-label">完成时间</span>
              <span class="detail-value">—</span>
            </div>
          </div>
        </div>
      </div>

      <div class="section-card mb-md">
        <div class="section-title">附件</div>
        <div class="section-body">
          <div v-if="!order.resultFile && attachments.length === 0" class="attachment-empty">
            <svg viewBox="0 0 20 20" fill="none" stroke="var(--muted)" stroke-width="1.5" width="18" height="18"><path d="M14 2v4H6V2M10 11v4M8 13h4"/><rect x="3" y="4" width="14" height="14" rx="2"/></svg>
            <span>暂无附件</span>
          </div>
          <div v-else class="attachment-list">
            <div v-if="order.resultFile" class="attachment-item">
              <svg viewBox="0 0 20 20" fill="none" stroke="var(--accent)" stroke-width="1.5" width="16" height="16"><path d="M14 2H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2z"/><path d="M12 10H8M12 14H8M10 6H8"/></svg>
              <span class="attachment-name">{{ order.resultFile }}</span>
            </div>
            <div v-for="(att, i) in attachments" :key="i" class="attachment-item">
              <svg viewBox="0 0 20 20" fill="none" stroke="var(--accent)" stroke-width="1.5" width="16" height="16"><path d="M14 2H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2z"/><path d="M12 10H8M12 14H8M10 6H8"/></svg>
              <span class="attachment-name">{{ att }}</span>
            </div>
          </div>
          <div class="attachment-upload">
            <label class="btn btn-sm btn-ghost upload-btn">
              <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="14" height="14"><path d="M10 3v10M5 8l5-5 5 5M3 15v2a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-2"/></svg>
              上传附件
              <input type="file" class="file-input" @change="handleUpload" />
            </label>
          </div>
        </div>
      </div>

      <div v-if="order.remark" class="section-card">
        <div class="section-title">备注</div>
        <div class="section-body">
          <p class="notes-text">{{ order.remark }}</p>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { useDoctorOrder } from '@/composables/useDoctorOrder'

const { fetchLabDoctorOrderDetail } = useDoctorOrder()

const route = useRoute()
const attachments = ref([])
const order = ref(null)

onMounted(async () => {
  try {
    order.value = await fetchLabDoctorOrderDetail(route.params.id)
  } catch (e) {
    console.error('加载检验详情失败', e)
  }
})

function labStatusClass(s) {
  const map = { PENDING: 'wait', PROCESSING: 'treating', COMPLETED: 'done' }
  return map[s] || ''
}
function labStatusLabel(s) {
  const map = { PENDING: '待检验', PROCESSING: '检验中', COMPLETED: '已完成' }
  return map[s] || s
}

function formatTime(t) {
  if (!t) return ''
  const d = new Date(t)
  return `${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}-${String(d.getDate()).padStart(2,'0')} ${String(d.getHours()).padStart(2,'0')}:${String(d.getMinutes()).padStart(2,'0')}`
}

function handleUpload(e) {
  const file = e.target.files?.[0]
  if (file) {
    attachments.value.push(file.name)
  }
  e.target.value = ''
}
</script>

<style scoped>
.mb-md { margin-bottom: 16px; }
.grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.detail-header { display: flex; align-items: center; gap: 14px; padding: 16px 20px; flex-wrap: wrap; }
.detail-avatar { width: 42px; height: 42px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 700 16px/1 var(--font-display); flex-shrink: 0; }
.detail-info { flex: 1; min-width: 0; }
.detail-info h3 { font: 600 16px/1 var(--font-display); margin: 0; }
.detail-meta { font: 400 12px/1.3 var(--font-body); color: var(--muted); margin: 4px 0 0; }
.detail-row { display: flex; padding: 8px 0; border-bottom: 1px solid var(--border); }
.detail-row.no-border { border-bottom: 0; }
.detail-label { width: 80px; font: 400 12px/1.4 var(--font-body); color: var(--muted); flex-shrink: 0; }
.detail-value { font: 400 13px/1.4 var(--font-body); color: var(--fg); }
.result-display p { font: 400 13px/1.6 var(--font-body); background: var(--bg); padding: 12px 14px; border-radius: 8px; margin: 0; white-space: pre-wrap; }
.result-empty p { font: 400 13px/1.4 var(--font-body); color: var(--muted); font-style: italic; }
.attachment-empty { display: flex; align-items: center; gap: 8px; font: 400 12px/1.4 var(--font-body); color: var(--muted); padding: 8px 0; }
.attachment-list { padding: 4px 0; }
.attachment-item { display: flex; align-items: center; gap: 8px; padding: 6px 0; font: 400 13px/1 var(--font-body); }
.attachment-name { color: var(--accent); }
.attachment-upload { padding: 8px 0 4px; }
.upload-btn { display: inline-flex; align-items: center; gap: 6px; cursor: pointer; }
.file-input { display: none; }
.notes-text { font: 400 13px/1.5 var(--font-body); color: var(--fg); margin: 0; }
</style>
