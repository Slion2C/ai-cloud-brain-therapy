<template>
  <Teleport to="body">
    <div v-if="open" class="drawer-mask" @click.self="onClose">
      <aside
        class="drawer"
        role="dialog"
        aria-modal="true"
        aria-labelledby="drawer-title"
      >
        <header class="drawer-header">
          <h3 id="drawer-title">AI 病历草稿</h3>
          <button type="button" class="drawer-close" @click="onClose" aria-label="关闭">×</button>
        </header>

        <div v-if="loading" class="drawer-loading">
          <div class="spinner" aria-hidden="true"></div>
          <p class="loading-title">AI 正在分析对话记录…</p>
          <p class="loading-hint">通常需要 1.5-2.5 秒</p>
        </div>

        <form v-else-if="draft" class="drawer-body" @submit.prevent="onSave">
          <div v-if="validationErrors.length" class="alert alert-danger" role="alert">
            <span>⚠</span>
            <div>
              <div v-for="err in validationErrors" :key="err">{{ err }}</div>
            </div>
          </div>

          <div class="field-group">
            <label for="f-complaint" class="required">主诉</label>
            <textarea id="f-complaint" v-model="local.chiefComplaint" rows="2" :aria-invalid="isInvalid('chiefComplaint')"></textarea>
            <div v-if="evidence.chiefComplaint.length" class="field-evidence">AI 依据：来源消息 #{{ evidence.chiefComplaint.map(i => i + 1).join(', #') }}</div>
          </div>

          <div class="field-group">
            <label for="f-present" class="required">现病史</label>
            <textarea id="f-present" v-model="local.presentHistory" rows="4" :aria-invalid="isInvalid('presentHistory')"></textarea>
            <div v-if="evidence.presentHistory.length" class="field-evidence">AI 依据：来源消息 #{{ evidence.presentHistory.map(i => i + 1).join(', #') }}</div>
          </div>

          <div class="field-group">
            <label for="f-past">既往史</label>
            <textarea id="f-past" v-model="local.pastHistory" rows="3"></textarea>
            <div v-if="evidence.pastHistory.length" class="field-evidence">AI 依据：来源消息 #{{ evidence.pastHistory.map(i => i + 1).join(', #') }}</div>
          </div>

          <div class="field-group">
            <label for="f-physical">体格检查</label>
            <textarea id="f-physical" v-model="local.physicalExam" rows="3"></textarea>
            <div v-if="evidence.physicalExam.length" class="field-evidence">AI 依据：来源消息 #{{ evidence.physicalExam.map(i => i + 1).join(', #') }}</div>
          </div>

          <div class="field-group">
            <label for="f-diagnosis" class="required">初步诊断</label>
            <textarea id="f-diagnosis" v-model="local.diagnosis" rows="3" :aria-invalid="isInvalid('diagnosis')"></textarea>
            <div v-if="evidence.diagnosis.length" class="field-evidence">AI 依据：综合上述所有字段</div>
          </div>

          <footer class="drawer-footer">
            <span class="draft-hint">医生可任意编辑后保存</span>
            <button type="button" class="btn btn-secondary" @click="onClose">取消</button>
            <button type="submit" class="btn btn-primary">保存病历</button>
          </footer>
        </form>

        <div v-else class="drawer-loading">
          <p>暂无草稿</p>
        </div>

        <!-- 关闭确认弹窗（自定义，不用浏览器原生 confirm） -->
        <div v-if="showCloseConfirm" class="close-confirm-mask" @click.self="cancelClose">
          <div class="close-confirm" role="alertdialog" aria-modal="true" aria-labelledby="close-confirm-title">
            <h4 id="close-confirm-title">放弃当前草稿？</h4>
            <p>当前 AI 生成的病历草稿未保存，关闭后将丢失。</p>
            <div class="close-confirm-actions">
              <button type="button" class="btn btn-secondary" @click="cancelClose">继续编辑</button>
              <button type="button" class="btn btn-danger" @click="confirmClose">放弃草稿</button>
            </div>
          </div>
        </div>
      </aside>
    </div>
  </Teleport>
</template>

<script setup>
import { ref, computed, watch } from 'vue'

const props = defineProps({
  open: { type: Boolean, default: false },
  loading: { type: Boolean, default: false },
  draft: {
    type: Object,
    default: null,
    // { chiefComplaint, presentHistory, pastHistory, physicalExam, diagnosis }
  },
})

const emit = defineEmits(['close', 'save'])

const local = ref({
  chiefComplaint: '',
  presentHistory: '',
  pastHistory: '',
  physicalExam: '',
  diagnosis: '',
})

const validationErrors = ref([])
const showCloseConfirm = ref(false)

// 从 draft 提取 value 字段（draft 是 { value, evidence } 结构）
const getValue = (field) => {
  const f = props.draft?.[field]
  if (!f) return ''
  return typeof f === 'string' ? f : (f.value || '')
}

const getEvidence = (field) => {
  const f = props.draft?.[field]
  if (!f || typeof f === 'string') return []
  return Array.isArray(f.evidence) ? f.evidence : []
}

const evidence = computed(() => ({
  chiefComplaint: getEvidence('chiefComplaint'),
  presentHistory: getEvidence('presentHistory'),
  pastHistory: getEvidence('pastHistory'),
  physicalExam: getEvidence('physicalExam'),
  diagnosis: getEvidence('diagnosis'),
}))

// 动态计算是否有未保存修改：与原始 draft.value 对比
const hasUnsavedChanges = computed(() => {
  if (!props.draft) return false
  return Object.keys(local.value).some(k => (local.value[k] || '') !== getValue(k))
})

// 每次 drawer 打开或 draft 变化时同步到 local
watch(
  () => [props.open, props.draft],
  ([isOpen, d]) => {
    if (isOpen && d) {
      local.value = {
        chiefComplaint: getValue('chiefComplaint'),
        presentHistory: getValue('presentHistory'),
        pastHistory: getValue('pastHistory'),
        physicalExam: getValue('physicalExam'),
        diagnosis: getValue('diagnosis'),
      }
      validationErrors.value = []
    }
  },
  { immediate: true }
)

function isInvalid(field) {
  return validationErrors.value.some(e => e.includes(fieldLabel(field)))
}

function fieldLabel(field) {
  return { chiefComplaint: '主诉', presentHistory: '现病史', diagnosis: '初步诊断' }[field]
}

function validate() {
  const errors = []
  if (!local.value.chiefComplaint.trim()) errors.push('主诉 必填')
  if (!local.value.presentHistory.trim()) errors.push('现病史 必填')
  if (!local.value.diagnosis.trim()) errors.push('初步诊断 必填')
  validationErrors.value = errors
  return errors.length === 0
}

function onSave() {
  if (!validate()) return
  emit('save', { ...local.value })
}

function onClose() {
  if (props.hasUnsavedChanges) {
    showCloseConfirm.value = true
    return
  }
  emit('close')
}

function confirmClose() {
  showCloseConfirm.value = false
  emit('close')
}

function cancelClose() {
  showCloseConfirm.value = false
}
</script>

<style scoped>
.drawer-mask { position: fixed; inset: 0; background: rgba(0,0,0,0.4); z-index: 1000; display: flex; justify-content: flex-end; }
.drawer { width: 480px; max-width: 100vw; height: 100vh; background: var(--surface); box-shadow: -8px 0 24px rgba(0,0,0,0.12); display: flex; flex-direction: column; overflow: hidden; }

.drawer-header { display: flex; align-items: center; justify-content: space-between; padding: 16px 20px; border-bottom: 1px solid var(--border); }
.drawer-header h3 { font: 600 16px/1 var(--font-display); margin: 0; }
.drawer-close { width: 32px; height: 32px; border: 0; background: transparent; cursor: pointer; font-size: 20px; color: var(--muted); border-radius: 6px; }
.drawer-close:hover { background: var(--fg-soft); color: var(--fg); }

.drawer-loading { display: flex; flex-direction: column; align-items: center; justify-content: center; flex: 1; gap: 8px; padding: 40px; }
.loading-title { font: 600 14px/1.4 var(--font-body); margin: 12px 0 0; }
.loading-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin: 0; }

.drawer-body { flex: 1; overflow-y: auto; padding: 20px; display: flex; flex-direction: column; gap: 14px; }
.field-group { display: flex; flex-direction: column; gap: 4px; }
.field-group label { font: 500 12px/1.3 var(--font-body); color: var(--fg); }
.field-group label.required::after { content: ' *'; color: var(--danger); }
.field-group textarea { padding: 8px 10px; border: 1px solid var(--border); border-radius: 8px; font: 13px/1.5 var(--font-body); outline: none; background: var(--bg); resize: vertical; font-family: var(--font-body); }
.field-group textarea:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.field-group textarea[aria-invalid="true"] { border-color: var(--danger); box-shadow: 0 0 0 3px var(--danger-soft); }

.drawer-footer { display: flex; gap: 8px; align-items: center; padding-top: 12px; border-top: 1px solid var(--border); margin-top: 4px; }
.draft-hint { font: 400 11px/1 var(--font-body); color: var(--muted); margin-right: auto; }

.alert { display: flex; gap: 8px; padding: 10px 14px; border-radius: 8px; font: 400 12px/1.5 var(--font-body); }
.alert-danger { background: var(--danger-soft); color: var(--danger); border: 1px solid color-mix(in oklch, var(--danger) 18%, transparent); }

/* AI 依据来源提示 */
.field-evidence { font: 400 11px/1.4 var(--font-mono); color: var(--accent); padding: 4px 8px; background: var(--accent-soft); border-radius: 4px; margin-top: 4px; }

/* 自定义关闭确认弹窗（覆盖在抽屉内部） */
.close-confirm-mask { position: absolute; inset: 0; background: rgba(0,0,0,0.4); display: grid; place-items: center; z-index: 10; }
.close-confirm { background: var(--surface); border-radius: var(--radius-md); padding: 24px; min-width: 320px; max-width: 400px; box-shadow: var(--shadow-lg); }
.close-confirm h4 { font: 600 15px/1.3 var(--font-display); margin: 0 0 8px; }
.close-confirm p { font: 400 13px/1.5 var(--font-body); color: var(--muted); margin: 0 0 16px; }
.close-confirm-actions { display: flex; gap: 8px; justify-content: flex-end; }

.btn-danger { padding: 8px 18px; background: var(--danger); color: #fff; border: 0; border-radius: var(--radius-md); font: 500 12px/1 var(--font-body); cursor: pointer; transition: background 0.15s; }
.btn-danger:hover { background: color-mix(in oklch, var(--danger) 85%, black); }
</style>
