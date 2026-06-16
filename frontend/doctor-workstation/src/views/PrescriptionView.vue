<template>
  <div>
    <!-- Patient info -->
    <div class="section-card mb-md">
      <div class="patient-context-bar">
        <div class="patient-context-avatar" aria-hidden="true">王</div>
        <div class="patient-context-info">
          <div class="patient-context-name">王建国
            <span class="patient-context-meta">男 · 67 岁 · 门诊号: M20260616001</span>
          </div>
          <div class="patient-context-tags">
            诊断: 疑似脑出血 · 高血压病 2 级 · 2 型糖尿病
            <span class="badge badge-danger">青霉素过敏</span>
          </div>
        </div>
      </div>
    </div>

    <!-- Validation error -->
    <div v-if="validationErrors.length" class="alert alert-danger mb-md" role="alert">
      <span>⚠</span>
      <div>
        <div v-for="err in validationErrors" :key="err">{{ err }}</div>
      </div>
    </div>

    <!-- Drug entries -->
    <div class="section-card">
      <div class="section-title">处方明细</div>
      <div class="section-body" id="drug-list">
        <div v-for="(drug, idx) in drugs" :key="idx" class="drug-entry">
          <button
            type="button"
            class="drug-remove"
            @click="removeDrug(idx)"
            :aria-label="'删除 ' + (drug.name || '未命名') + ' 药品'"
          >×</button>
          <div class="form-row">
            <div class="form-group">
              <label :for="'drug-name-' + idx" class="required">药品名称</label>
              <input :id="'drug-name-' + idx" type="text" class="form-control" v-model="drug.name" placeholder="输入药品名称" aria-required="true" />
            </div>
            <div class="form-group">
              <label :for="'drug-spec-' + idx" class="required">规格</label>
              <input :id="'drug-spec-' + idx" type="text" class="form-control" v-model="drug.spec" placeholder="如 250ml:50g" />
            </div>
          </div>
          <div class="form-row-3">
            <div class="form-group">
              <label :for="'drug-dosage-' + idx" class="required">用量</label>
              <input :id="'drug-dosage-' + idx" type="text" class="form-control" v-model="drug.dosage" placeholder="如 250ml" />
            </div>
            <div class="form-group">
              <label :for="'drug-freq-' + idx" class="required">频次</label>
              <select :id="'drug-freq-' + idx" class="form-control" v-model="drug.frequency">
                <option>每日 1 次</option>
                <option>每日 2 次</option>
                <option>每日 3 次</option>
                <option>每 6 小时 1 次</option>
                <option>每 8 小时 1 次</option>
                <option>必要时</option>
              </select>
            </div>
            <div class="form-group">
              <label :for="'drug-route-' + idx" class="required">用法</label>
              <select :id="'drug-route-' + idx" class="form-control" v-model="drug.route">
                <option>口服</option>
                <option>静脉滴注</option>
                <option>静脉注射</option>
                <option>肌肉注射</option>
                <option>外用</option>
              </select>
            </div>
          </div>
          <div class="form-row">
            <div class="form-group">
              <label :for="'drug-qty-' + idx" class="required">数量</label>
              <input :id="'drug-qty-' + idx" type="number" class="form-control" v-model="drug.quantity" placeholder="数量" min="1" step="1" />
            </div>
            <div class="form-group">
              <label :for="'drug-note-' + idx">注意事项</label>
              <input :id="'drug-note-' + idx" type="text" class="form-control" v-model="drug.note" placeholder="用药注意事项" />
            </div>
          </div>
        </div>
        <div class="add-drug-wrap">
          <button type="button" class="btn btn-ghost btn-sm" @click="addDrug">+ 添加药品</button>
        </div>
      </div>
      <div class="rx-footer">
        <div class="rx-count">共 <span>{{ drugs.length }}</span> 种药品</div>
        <div class="rx-actions">
          <button type="button" class="btn btn-secondary" @click="saveDraft">暂存</button>
          <button type="button" class="btn btn-primary" @click="submitPrescription" :disabled="submitting">
            <span v-if="submitting" class="spinner spinner-sm" aria-hidden="true"></span>
            {{ submitting ? '提交中...' : '提交并触发 AI 审核' }}
          </button>
        </div>
      </div>
    </div>

    <!-- Review Modal -->
    <div class="modal-overlay" :class="{ open: showModal }" role="dialog" aria-modal="true" aria-label="AI 处方审核中">
      <div class="modal">
        <div class="modal-header">
          <h3>AI 处方审核中</h3>
          <button type="button" class="modal-close" @click="showModal = false" aria-label="关闭">×</button>
        </div>
        <div class="modal-body modal-body-spinner">
          <div class="spinner"></div>
          <p class="modal-spinner-text">正在审核处方...</p>
          <p class="modal-spinner-hint">AI 正在分析药物相互作用及用药风险</p>
        </div>
      </div>
    </div>

    <!-- Toast -->
    <Teleport to="body">
      <div class="toast" :class="[toastClass, toastVisible ? 'show' : '']" role="alert" aria-live="polite">{{ toastMsg }}</div>
    </Teleport>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'

const router = useRouter()
const showModal = ref(false)
const submitting = ref(false)
const validationErrors = ref([])
const toastVisible = ref(false)
const toastMsg = ref('')
const toastClass = ref('info')

const drugs = ref([
  { name: '甘露醇注射液', spec: '250ml:50g', dosage: '250ml', frequency: '每日 2 次', route: '静脉滴注', quantity: '3', note: '监测肾功能' },
  { name: '氨甲环酸注射液', spec: '5ml:0.5g', dosage: '1g', frequency: '每日 2 次', route: '静脉滴注', quantity: '6', note: '' },
])

function addDrug() {
  drugs.value.push({ name: '', spec: '', dosage: '', frequency: '每日 1 次', route: '口服', quantity: '', note: '' })
}

function removeDrug(idx) {
  if (drugs.value.length <= 1) { showToastMsg('至少保留一种药品', 'warning'); return }
  drugs.value.splice(idx, 1)
}

function validate() {
  const errors = []
  drugs.value.forEach((drug, i) => {
    if (!drug.name.trim()) errors.push('第 ' + (i + 1) + ' 项药品名称不能为空')
    if (!drug.spec.trim()) errors.push('第 ' + (i + 1) + ' 项规格不能为空')
    if (!drug.dosage.trim()) errors.push('第 ' + (i + 1) + ' 项用量不能为空')
    if (!drug.quantity || parseInt(drug.quantity) < 1) errors.push('第 ' + (i + 1) + ' 项数量无效')
  })
  validationErrors.value = errors
  return errors.length === 0
}

function saveDraft() {
  showToastMsg('处方已暂存', 'info')
}

function submitPrescription() {
  if (!validate()) return
  submitting.value = true
  showModal.value = true
  setTimeout(() => {
    showModal.value = false
    submitting.value = false
    showToastMsg('处方已提交，AI 审核完成', 'success')
    setTimeout(() => router.push('/prescription-review'), 800)
  }, 2500)
}

function showToastMsg(msg, type) {
  toastMsg.value = msg
  toastClass.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}
</script>

<style scoped>
.patient-context-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; }
.patient-context-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.patient-context-info { flex: 1; min-width: 0; }
.patient-context-name { font: 600 14px/1 var(--font-body); display: flex; align-items: center; flex-wrap: wrap; gap: 4px; }
.patient-context-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.patient-context-tags { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 3px; }

.drug-entry { background: oklch(98% 0.005 160); border: 1px solid var(--border); border-radius: 8px; padding: 16px; margin-bottom: 10px; position: relative; }
.drug-remove { position: absolute; top: 8px; right: 8px; width: 24px; height: 24px; border: 0; background: transparent; cursor: pointer; color: var(--muted); border-radius: 50%; display: grid; place-items: center; font-size: 16px; transition: background 0.15s, color 0.15s; }
.drug-remove:hover { background: var(--danger-soft); color: var(--danger); }
.add-drug-wrap { padding: 2px 0; }
.rx-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px; }
.rx-count { font: 400 12px/1 var(--font-body); color: var(--muted); }
.rx-actions { display: flex; gap: 8px; align-items: center; }

.modal-body-spinner { text-align: center; }
.modal-spinner-text { font: 500 14px/1.4 var(--font-body); margin-top: 16px; }
.modal-spinner-hint { font: 400 12px/1.4 var(--font-body); color: var(--muted); margin-top: 6px; }
</style>
