<template>
  <div>
    <!-- Patient context -->
    <div class="section-card mb-md">
      <div class="patient-context-bar">
        <div class="patient-context-avatar" aria-hidden="true">王</div>
        <div class="patient-context-info">
          <div class="patient-context-name">王建国
            <span class="patient-context-meta">男 · 67 岁 · 排队号 01</span>
          </div>
          <div class="patient-context-complaint">主诉: 突发性头痛伴呕吐 2 小时</div>
        </div>
      </div>
    </div>

    <!-- Status bar -->
    <div class="status-bar" :class="statusClass" role="status" aria-live="polite">
      <span>{{ statusText }}</span>
    </div>

    <!-- Validation error alert -->
    <div v-if="validationErrors.length" class="alert alert-danger mb-md" role="alert">
      <span>⚠</span>
      <div>
        <div v-for="err in validationErrors" :key="err">{{ err }}</div>
      </div>
    </div>

    <!-- Form -->
    <div class="section-card">
      <div class="section-title">问诊记录</div>
      <div class="section-body">
        <div class="form-group">
          <label for="complaint" class="required">主诉</label>
          <textarea id="complaint" class="form-control" v-model="complaint" placeholder="患者主要症状、持续时间…" rows="2" aria-required="true"></textarea>
        </div>
        <div class="form-group">
          <label for="presentHistory" class="required">现病史</label>
          <textarea id="presentHistory" class="form-control" v-model="presentHistory" placeholder="起病情况、症状演变、诊疗经过…" rows="4" aria-required="true"></textarea>
        </div>
        <div class="form-group">
          <label for="pastHistory" class="required">既往史</label>
          <textarea id="pastHistory" class="form-control" v-model="pastHistory" placeholder="既往疾病史、手术史、过敏史…" rows="3" aria-required="true"></textarea>
        </div>
        <div class="form-row">
          <div class="form-group">
            <label for="physicalExam">体格检查</label>
            <textarea id="physicalExam" class="form-control" v-model="physicalExam" placeholder="生命体征、神经系统检查…" rows="3"></textarea>
          </div>
          <div class="form-group">
            <label for="diagnosis" class="required">初步诊断</label>
            <textarea id="diagnosis" class="form-control" v-model="diagnosis" placeholder="初步诊断意见…" rows="3" aria-required="true"></textarea>
          </div>
        </div>
        <div class="form-group">
          <label for="notes">问诊备注</label>
          <textarea id="notes" class="form-control" v-model="notes" placeholder="其他需要记录的信息…" rows="2"></textarea>
        </div>
      </div>
      <div class="form-footer">
        <button type="button" class="btn btn-secondary" @click="saveDraft">暂存草稿</button>
        <button type="button" class="btn btn-primary" @click="saveAndGenerate" :disabled="saving">
          <span v-if="saving" class="spinner spinner-sm" aria-hidden="true"></span>
          {{ saving ? '保存中...' : '保存并生成 AI 病历' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()
const status = ref('editing')
const saving = ref(false)
const validationErrors = ref([])

const complaint = ref('突发性头痛伴呕吐 2 小时')
const presentHistory = ref('患者于 2 小时前无明显诱因出现剧烈头痛，呈持续性胀痛，伴恶心呕吐 2 次，呕吐物为胃内容物。无发热、无意识障碍、无肢体抽搐。既往有高血压病史。')
const pastHistory = ref('高血压病 10 年，2 型糖尿病 3 年，腔隙性脑梗死病史 2 年。青霉素过敏。')
const physicalExam = ref('T 36.8℃, BP 165/95mmHg, HR 88次/分, R 20次/分。神清，精神差，双侧瞳孔等大等圆，对光反射灵敏。颈抵抗可疑阳性，病理征未引出。')
const diagnosis = ref('疑似脑出血？蛛网膜下腔出血待排')
const notes = ref('建议急诊行头颅 CT 检查，监测血压变化。')

const statusClass = computed(() => {
  const map = { editing: 'editing', saving: 'saving', saved: 'saved', 'ai-triggered': 'ai-triggered' }
  return map[status.value] || 'editing'
})
const statusText = computed(() => {
  const map = {
    editing: '编辑中 - 请填写以下问诊项目',
    saving: '保存中...',
    saved: '保存成功，正在触发 AI 病历生成...',
    'ai-triggered': 'AI 病历生成中...'
  }
  return map[status.value] || ''
})

function validate() {
  const errors = []
  if (!complaint.value.trim()) errors.push('请填写主诉')
  if (!presentHistory.value.trim()) errors.push('请填写现病史')
  if (!pastHistory.value.trim()) errors.push('请填写既往史')
  if (!diagnosis.value.trim()) errors.push('请填写初步诊断')
  validationErrors.value = errors
  return errors.length === 0
}

function saveDraft() {
  if (!validate()) return
  status.value = 'saving'
  setTimeout(() => { status.value = 'editing' }, 500)
}

function saveAndGenerate() {
  if (!validate()) return
  status.value = 'saving'
  saving.value = true
  setTimeout(() => {
    status.value = 'saved'
    setTimeout(() => {
      status.value = 'ai-triggered'
      setTimeout(() => { router.push('/ai-records') }, 1500)
    }, 1000)
  }, 1200)
}
</script>

<style scoped>
.patient-context-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; }
.patient-context-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.patient-context-info { flex: 1; min-width: 0; }
.patient-context-name { font: 600 14px/1 var(--font-body); display: flex; align-items: center; flex-wrap: wrap; gap: 4px; }
.patient-context-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.patient-context-complaint { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 3px; }

.status-bar { display: flex; align-items: center; gap: 8px; padding: 9px 16px; border-radius: 8px; font: 500 12px/1 var(--font-body); margin-bottom: 16px; }
.status-bar.editing { background: var(--info-soft); color: var(--info); }
.status-bar.saving { background: var(--warning-soft); color: var(--warning); }
.status-bar.saved { background: var(--success-soft); color: var(--success); }
.status-bar.ai-triggered { background: var(--accent-soft); color: var(--accent); }

.form-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; gap: 10px; justify-content: flex-end; align-items: center; }
</style>
