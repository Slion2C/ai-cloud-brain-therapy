<template>
  <div>
    <div class="content-header fade-in">
      <div>
        <h2>检查申请</h2>
        <p>影像、功能、内镜、专科操作检查开单</p>
      </div>
      <button type="button" class="back-button" @click="returnToEncounter" aria-label="返回门诊接诊工作台"><span aria-hidden="true">←</span>返回接诊</button>
    </div>

    <div class="section-card mb-md">
      <div class="create-bar">
        <div class="create-avatar">{{ currentPatient?.patientName?.[0] || '患' }}</div>
        <div class="create-info">
          <div class="create-name">{{ currentPatient?.patientName }} <span class="create-meta">{{ currentPatient?.gender }} · {{ currentPatient?.age }} 岁</span></div>
          <div class="create-complaint">主诉: {{ currentPatient?.chiefComplaint }}</div>
        </div>
        <div class="patient-switcher">
          <select class="switcher-select" v-model="selectedPatientId">
            <option v-for="p in queuePatients" :key="p.patientId" :value="p.patientId">
              {{ p.queueNo }} {{ p.patientName }} ({{ p.gender }}/{{ p.age }})
            </option>
          </select>
          <svg class="switcher-chevron" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12"><path d="M4 6l4 4 4-4"/></svg>
        </div>
      </div>
    </div>

    <div class="section-card order-card">
      <div class="order-section-heading">
        <div><div class="section-title">选择检查项目</div><p class="section-subtitle">可多选，提交前请核对检查目的和患者信息</p></div>
        <span class="selection-count">已选 {{ selected.length }} 项</span>
      </div>
      <div class="section-body">
        <div v-if="loadingItems" class="order-empty" role="status">正在加载可用检查项目…</div>
        <div v-else-if="loadError" class="order-empty order-empty-error" role="alert">{{ loadError }}</div>
        <div v-else-if="availableItemCount === 0" class="order-empty" role="status">
          <strong>当前暂无可开检查项目</strong>
          <span>项目目录为空，暂不能提交检查申请。</span>
        </div>
        <template v-else>
          <div class="order-toolbar">
            <label class="search-field"><span class="sr-only">搜索检查项目</span><input v-model="searchQuery" type="search" placeholder="搜索检查项目名称" /><span aria-hidden="true">⌕</span></label>
            <button v-if="selected.length" type="button" class="text-button" @click="clearSelection">清空已选</button>
            <span class="visible-count">显示 {{ visibleItemCount }} / {{ availableItemCount }} 项</span>
          </div>
          <div v-if="visibleItemCount === 0" class="filtered-empty">没有匹配的检查项目，请更换关键词。</div>
          <div v-for="(group, groupKey) in filteredExamGroups" :key="groupKey" class="exam-group-block">
            <template v-if="group.items.length">
              <h4 class="exam-group-title">{{ group.label }}
                <span class="exam-group-count">{{ group.items.length }} 项</span>
              </h4>
              <div class="exam-grid">
                <div v-for="item in group.items" :key="item.itemId" class="exam-checkbox">
                  <label>
                    <input type="checkbox" :value="item.itemId" v-model="selected" :disabled="loadingExistingOrders || !!existingOrder(item.itemId)" />
                    <span class="exam-card-content"><strong class="exam-name">{{ item.itemName }}</strong><small>{{ item.category || '检查项目' }}<span v-if="item.price != null"> · ¥{{ item.price }}</span></small><em v-if="existingOrder(item.itemId)" class="existing-order-hint">已开立 · {{ orderStatusText(existingOrder(item.itemId).status) }}</em></span>
                  </label>
                </div>
              </div>
            </template>
          </div>
        </template>
        <div class="form-group" style="margin-top:20px;">
          <label>检查目的 / 注意事项</label>
          <input type="text" class="form-control" v-model="notes" placeholder="如：急诊头颅 CT 排除脑出血" />
        </div>
        <div v-if="selectedItems.length" class="selected-summary" aria-live="polite"><div class="selected-summary-head"><strong>本次已选</strong><span>{{ selectedItems.length }} 项</span></div><div class="selected-tags"><button v-for="item in selectedItems" :key="item.itemId" type="button" :aria-label="'移除 ' + item.itemName" @click="removeSelected(item.itemId)">{{ item.itemName }} <span aria-hidden="true">×</span></button></div></div>
      </div>
      <div v-if="submitError" class="order-submit-error" role="alert">{{ submitError }} <button type="button" class="btn btn-outline btn-sm" @click="submitOrder">重试</button></div>
      <div class="form-footer">
        <span class="footer-status">{{ selected.length ? `已选择 ${selected.length} 项` : selectableItemCount ? '请选择至少一个检查项目' : '本次挂号项目均已开立' }}</span>
        <button class="btn btn-secondary" type="button" @click="returnToEncounter">返回接诊</button>
        <button class="btn btn-primary" @click="submitOrder" :disabled="submitting || loadingItems || loadingExistingOrders || availableItemCount === 0 || selectableItemCount === 0 || selected.length === 0">
          {{ submitting ? '提交中...' : '确认开单' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import { useDoctorPatient } from '@/composables/useDoctorPatient'

const route = useRoute()
const router = useRouter()

const { fetchExamItems, createExamOrder, fetchDoctorExamOrders } = useDoctorOrder()
const { fetchDoctorPatientQueue } = useDoctorPatient()

const selectedPatientId = ref(Number(route.query.patientId) || 1)
const routeDiagnosis = String(route.query.diagnosis || '')
const queuePatients = ref([])
const examItems = ref([])
const selected = ref([])
const searchQuery = ref('')
const notes = ref('')
const submitting = ref(false)
const loadingItems = ref(true)
const loadError = ref('')
const submitError = ref('')
const existingOrders = ref([])
const loadingExistingOrders = ref(false)
let existingOrderRequest = 0

const currentPatient = computed(() =>
  queuePatients.value.find(p => p.patientId === selectedPatientId.value) || queuePatients.value[0] || null
)

const examGroups = computed(() => {
  const groups = {
    imaging: { label: '一、影像类检查', items: [] },
    functional: { label: '二、功能检查', items: [] },
    endoscopy: { label: '三、内镜微创检查', items: [] },
    procedure: { label: '四、专科操作类检查', items: [] },
  }
  for (const item of examItems.value) {
    const category = examCategoryKey(item.category)
    if (item.enabled !== false && item.status !== 'inactive' && category && groups[category]) {
      groups[category].items.push(item)
    }
  }
  return groups
})
const availableItemCount = computed(() => Object.values(examGroups.value).reduce((total, group) => total + group.items.length, 0))
const selectableItemCount = computed(() => Object.values(examGroups.value).reduce((total, group) => total + group.items.filter(item => !existingOrder(item.itemId)).length, 0))
const filteredExamGroups = computed(() => {
  const query = searchQuery.value.trim().toLowerCase()
  return Object.fromEntries(Object.entries(examGroups.value).map(([key, group]) => [key, {
    ...group,
    items: group.items.filter(item => !query || [item.itemName, item.category, item.description].some(value => String(value || '').toLowerCase().includes(query))),
  }]))
})
const visibleItemCount = computed(() => Object.values(filteredExamGroups.value).reduce((total, group) => total + group.items.length, 0))
const selectedItems = computed(() => examItems.value.filter(item => selected.value.includes(item.itemId)))

function examCategoryKey(value) {
  const category = String(value || '').toLowerCase()
  if (category.includes('影像') || category.includes('超声') || category.includes('imaging') || category.includes('ultrasound')) return 'imaging'
  if (category.includes('功能') || category.includes('functional')) return 'functional'
  if (category.includes('内镜') || category.includes('endoscopy')) return 'endoscopy'
  if (category.includes('专科') || category.includes('操作') || category.includes('procedure')) return 'procedure'
  return ['imaging', 'functional', 'endoscopy', 'procedure'].includes(category) ? category : ''
}

watch(selectedPatientId, async () => {
  selected.value = []
  notes.value = ''
  searchQuery.value = ''
  await refreshExistingOrders()
})

function existingOrder(itemId) {
  return existingOrders.value.find(order => Number(order.itemId) === Number(itemId) && String(order.status || '').toUpperCase() !== 'CANCELLED')
}

function orderStatusText(status) {
  const labels = { PENDING: '待完成', PROCESSING: '进行中', COMPLETED: '已完成' }
  return labels[String(status || '').toUpperCase()] || '已开立'
}

function clearSelection() { selected.value = [] }
function removeSelected(itemId) { selected.value = selected.value.filter(id => id !== itemId) }
function returnToEncounter() {
  const query = {}
  if (route.query.patientId) query.patientId = String(route.query.patientId)
  if (route.query.registrationId) query.registrationId = String(route.query.registrationId)
  router.push({ path: '/workbench', query })
}

onMounted(async () => {
  loadingItems.value = true
  loadError.value = ''
  try {
    const [items, queue] = await Promise.all([
      fetchExamItems(),
      fetchDoctorPatientQueue(),
    ])
    examItems.value = normalizeExamItems(items)
    queuePatients.value = queue
    await refreshExistingOrders()
  } catch (e) {
    console.error('Failed to load exam data', e)
    loadError.value = '检查项目加载失败，暂不能开单，请刷新后重试。'
  } finally {
    loadingItems.value = false
  }
})

async function refreshExistingOrders() {
  const requestId = ++existingOrderRequest
  const patient = currentPatient.value
  loadingExistingOrders.value = true
  existingOrders.value = []
  if (!patient?.patientId) {
    if (requestId === existingOrderRequest) loadingExistingOrders.value = false
    return
  }
  try {
    const orders = await fetchDoctorExamOrders({
      patientId: patient.patientId,
      registrationId: patient.registrationId || route.query.registrationId,
    })
    if (requestId === existingOrderRequest) existingOrders.value = orders
  } catch (e) {
    // The server remains the source of truth; a failed lookup should not
    // expose another patient's orders or prevent the catalog from rendering.
    if (requestId === existingOrderRequest) console.warn('Failed to load existing exam orders', e)
  } finally {
    if (requestId === existingOrderRequest) loadingExistingOrders.value = false
  }
}

function normalizeExamItems(items) {
  if (!Array.isArray(items)) return []
  return items.map(item => ({
    ...item,
    itemId: Number(item.itemId ?? item.id),
    itemName: String(item.itemName || item.name || item.examItemName || '').trim(),
    category: item.category || item.type || item.examType || '',
  })).filter(item => Number.isFinite(item.itemId) && item.itemName)
}

async function submitOrder() {
  if (loadingItems.value || availableItemCount.value === 0 || selected.value.length === 0) return
  if (submitting.value) return
  submitting.value = true
  submitError.value = ''
  try {
    await createExamOrder({
      registrationId: currentPatient.value?.registrationId || 0,
      patientId: currentPatient.value?.patientId || 0,
      itemIds: selected.value,
      clinicalDiagnosis: routeDiagnosis || currentPatient.value?.chiefComplaint || '',
      purpose: notes.value || '常规检查',
      remark: notes.value || undefined,
    })
    const query = new URLSearchParams({ patientId: String(currentPatient.value?.patientId || selectedPatientId.value) })
    if (currentPatient.value?.registrationId) query.set('registrationId', String(currentPatient.value.registrationId))
    router.push({ path: '/results/exam', query: Object.fromEntries(query.entries()) })
  } catch (e) {
    console.error('Failed to create exam order', e)
    const message = e instanceof Error ? e.message : ''
    submitError.value = message.includes('已开立该检查项目')
      ? '该检查项目已为本次挂号开立，请在检查结果或检查列表查看。'
      : (message || '检查开单失败，请重试')
    await refreshExistingOrders()
  } finally {
    submitting.value = false
  }
}
</script>

<style scoped>
.create-bar { display: flex; align-items: center; gap: 12px; padding: 14px 20px; flex-wrap: wrap; }
.create-avatar { width: 38px; height: 38px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 14px/1 var(--font-display); flex-shrink: 0; }
.create-info { flex: 1; min-width: 0; }
.create-name { font: 600 14px/1 var(--font-body); display: flex; align-items: center; flex-wrap: wrap; gap: 4px; }
.create-meta { font: 400 12px/1 var(--font-body); color: var(--muted); }
.create-complaint { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 3px; }

.patient-switcher { position: relative; margin-left: auto; }
.switcher-select { appearance: none; -webkit-appearance: none; -moz-appearance: none; padding: 6px 28px 6px 10px; border: 1px solid var(--border); border-radius: 6px; font: 500 12px/1.3 var(--font-body); color: var(--fg); background: var(--surface); cursor: pointer; outline: none; min-width: 120px; }
.switcher-select:focus { border-color: var(--accent); }
.switcher-chevron { position: absolute; right: 8px; top: 50%; transform: translateY(-50%); color: var(--muted); pointer-events: none; }
.order-card { overflow: visible; }
.order-section-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding: 16px 20px 0; }
.section-subtitle { margin-top: 4px; color: var(--muted); font-size: 11px; }
.selection-count { padding: 5px 8px; border-radius: 999px; background: var(--accent-soft); color: var(--accent); font-size: 11px; white-space: nowrap; }
.exam-checkbox:has(input:disabled) { opacity: .62; }
.exam-checkbox:has(input:disabled) .exam-card-content { cursor: not-allowed; }
.existing-order-hint { display: block; margin-top: 3px; color: var(--muted); font-style: normal; font-size: 10px; }
.order-toolbar { display: flex; align-items: center; gap: 10px; margin-bottom: 16px; }
.search-field { position: relative; display: flex; align-items: center; flex: 1; min-width: 180px; }
.search-field input { width: 100%; padding: 9px 32px 9px 10px; border: 1px solid var(--border); border-radius: 7px; background: var(--surface); color: var(--fg); outline: none; font-size: 12px; }
.search-field input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.search-field > span:last-child { position: absolute; right: 10px; color: var(--muted); font-size: 17px; line-height: 1; }
.text-button { border: 0; background: transparent; color: var(--accent); cursor: pointer; font-size: 11px; white-space: nowrap; }
.visible-count { color: var(--muted); font-size: 11px; white-space: nowrap; }
.filtered-empty { padding: 20px; border: 1px dashed var(--border); border-radius: 8px; color: var(--muted); text-align: center; font-size: 12px; }

.exam-group-block { margin-bottom: 20px; }
.exam-group-block:last-child { margin-bottom: 0; }
.exam-group-title { font: 600 14px/1 var(--font-body); margin-bottom: 10px; padding-bottom: 8px; border-bottom: 1px solid var(--border); display: flex; align-items: center; gap: 8px; }
.exam-group-count { font: 400 11px/1 var(--font-body); color: var(--muted); }
.order-empty { display: grid; place-items: center; gap: 6px; min-height: 150px; padding: 24px; border: 1px dashed var(--border); border-radius: 8px; color: var(--muted); text-align: center; font-size: 12px; }
.order-empty strong { color: var(--fg); font-size: 13px; }
.order-empty-error { color: var(--danger); border-color: color-mix(in oklch, var(--danger) 30%, var(--border)); background: var(--danger-soft); }
.exam-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 8px; }
.exam-checkbox label { display: flex; align-items: flex-start; gap: 9px; min-height: 62px; font: 400 13px/1.4 var(--font-body); cursor: pointer; padding: 10px 12px; border: 1px solid var(--border); border-radius: 8px; transition: border-color 0.15s, background 0.15s; box-sizing: border-box; }
.exam-checkbox input { margin-top: 3px; accent-color: var(--accent); }
.exam-checkbox label:has(input:checked) { border-color: var(--accent); background: var(--accent-soft); }
.exam-card-content { display: grid; gap: 4px; min-width: 0; }
.exam-name { font-weight: 600; }
.exam-card-content small { color: var(--muted); font-size: 10px; }
.exam-dept { font-size: 11px; color: var(--muted); margin-left: auto; }
.selected-summary { margin-top: 16px; padding: 12px; border: 1px solid var(--border); border-radius: 8px; background: color-mix(in oklch, var(--bg) 55%, var(--surface)); }
.selected-summary-head { display: flex; justify-content: space-between; color: var(--muted); font-size: 11px; }
.selected-summary-head strong { color: var(--fg); }
.selected-tags { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
.selected-tags button { padding: 5px 8px; border: 1px solid var(--border); border-radius: 999px; background: var(--surface); color: var(--fg); cursor: pointer; font-size: 11px; }
.selected-tags button:hover { border-color: var(--accent); color: var(--accent); }
.form-footer { position: sticky; bottom: 0; z-index: 2; padding: 14px 20px; border-top: 1px solid var(--border); display: flex; gap: 10px; justify-content: flex-end; align-items: center; background: color-mix(in oklch, var(--surface) 94%, transparent); backdrop-filter: blur(8px); }
.order-submit-error { margin: 0 20px 12px; padding: 10px 12px; color: var(--danger, #b42318); background: color-mix(in oklch, var(--danger, #b42318) 8%, transparent); display: flex; align-items: center; gap: 10px; }
.footer-status { margin-right: auto; color: var(--muted); font-size: 11px; }
.content-header { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.back-button { display: inline-flex; align-items: center; gap: 6px; flex-shrink: 0; padding: 7px 11px; border: 1px solid var(--border); border-radius: 7px; background: var(--surface); color: var(--fg); font: 500 12px/1.2 var(--font-body); cursor: pointer; }
.back-button:hover { border-color: var(--accent); color: var(--accent); background: var(--accent-soft); }
@media (max-width: 700px) { .order-section-heading { flex-direction: column; } .order-toolbar { align-items: stretch; flex-wrap: wrap; } .search-field { flex-basis: 100%; } .visible-count { margin-left: auto; } .form-footer { flex-wrap: wrap; } .footer-status { flex-basis: 100%; margin-right: 0; } }
</style>
