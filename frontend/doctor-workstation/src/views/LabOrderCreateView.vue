<template>
  <div>
    <div class="content-header fade-in">
      <div>
        <h2>检验申请</h2>
        <p>血液、体液、微生物、病理检验开单</p>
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
        <div><div class="section-title">选择检验项目</div><p class="section-subtitle">可多选，提交前请核对标本类型和检验目的</p></div>
        <span class="selection-count">已选 {{ selected.length }} 项</span>
      </div>
      <div class="section-body">
        <div v-if="loadingItems" class="order-empty" role="status">正在加载可用检验项目…</div>
        <div v-else-if="loadError" class="order-empty order-empty-error" role="alert">{{ loadError }}</div>
        <div v-else-if="availableItemCount === 0" class="order-empty" role="status">
          <strong>当前暂无可开检验项目</strong>
          <span>项目目录为空，暂不能提交检验申请。</span>
        </div>
        <template v-else>
          <div class="order-toolbar">
            <label class="search-field"><span class="sr-only">搜索检验项目</span><input v-model="searchQuery" type="search" placeholder="搜索检验项目名称" /><span aria-hidden="true">⌕</span></label>
            <button v-if="selected.length" type="button" class="text-button" @click="clearSelection">清空已选</button>
            <span class="visible-count">显示 {{ visibleItemCount }} / {{ availableItemCount }} 项</span>
          </div>
          <div v-if="visibleItemCount === 0" class="filtered-empty">没有匹配的检验项目，请更换关键词。</div>
          <div v-for="(group, groupKey) in filteredLabGroups" :key="groupKey" class="lab-group-block">
            <template v-if="group.items.length">
              <h4 class="lab-group-title">{{ group.label }}
                <span class="lab-group-count">{{ group.items.length }} 项</span>
              </h4>
              <div class="lab-grid">
                <div v-for="item in group.items" :key="item.itemId" class="lab-checkbox">
                  <label>
                    <input type="checkbox" :value="item.itemId" v-model="selected" :disabled="loadingExistingOrders || !!existingOrder(item.itemId)" />
                    <span class="lab-card-content"><strong>{{ item.itemName }}</strong><small>{{ item.sampleType || '标本待确认' }}<span v-if="item.price != null"> · ¥{{ item.price }}</span></small><em v-if="existingOrder(item.itemId)" class="existing-order-hint">已开立 · {{ orderStatusText(existingOrder(item.itemId).status) }}</em></span>
                  </label>
                </div>
              </div>
            </template>
          </div>
        </template>
        <div class="form-group" style="margin-top:16px;">
          <label>备注</label>
          <input type="text" class="form-control" v-model="notes" placeholder="检验目的或注意事项" />
        </div>
        <div v-if="selectedItems.length" class="selected-summary" aria-live="polite"><div class="selected-summary-head"><strong>本次已选</strong><span>{{ selectedItems.length }} 项</span></div><div class="selected-tags"><button v-for="item in selectedItems" :key="item.itemId" type="button" :aria-label="'移除 ' + item.itemName" @click="removeSelected(item.itemId)">{{ item.itemName }} <span aria-hidden="true">×</span></button></div></div>
      </div>
      <div v-if="submitError" class="order-submit-error" role="alert">{{ submitError }} <button type="button" class="btn btn-outline btn-sm" @click="submitOrder">重试</button></div>
      <div class="form-footer">
        <span class="footer-status">{{ selected.length ? `已选择 ${selected.length} 项` : selectableItemCount ? '请选择至少一个检验项目' : '本次挂号项目均已开立' }}</span>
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

const { fetchLabItems, createLabOrder, fetchDoctorLabOrders } = useDoctorOrder()
const { fetchDoctorPatientQueue } = useDoctorPatient()

const selectedPatientId = ref(Number(route.query.patientId) || 1)
const routeDiagnosis = String(route.query.diagnosis || '')
const queuePatients = ref([])
const labItems = ref([])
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

const labGroups = computed(() => {
  const groups = {
    blood: { label: '一、血液检验', items: [] },
    urine: { label: '二、尿液检验', items: [] },
    stool: { label: '三、粪便检验', items: [] },
    microbiology: { label: '四、微生物/病原检验', items: [] },
    pathology: { label: '五、病理检验', items: [] },
    other: { label: '六、其他体液检验', items: [] },
  }
  for (const item of labItems.value) {
    const sampleType = labSampleTypeKey(item.sampleType)
    if (item.enabled !== false && item.status !== 'inactive' && sampleType && groups[sampleType]) {
      groups[sampleType].items.push(item)
    }
  }
  return groups
})
const availableItemCount = computed(() => Object.values(labGroups.value).reduce((total, group) => total + group.items.length, 0))
const selectableItemCount = computed(() => Object.values(labGroups.value).reduce((total, group) => total + group.items.filter(item => !existingOrder(item.itemId)).length, 0))
const filteredLabGroups = computed(() => {
  const query = searchQuery.value.trim().toLowerCase()
  return Object.fromEntries(Object.entries(labGroups.value).map(([key, group]) => [key, {
    ...group,
    items: group.items.filter(item => !query || [item.itemName, item.sampleType, item.category, item.description].some(value => String(value || '').toLowerCase().includes(query))),
  }]))
})
const visibleItemCount = computed(() => Object.values(filteredLabGroups.value).reduce((total, group) => total + group.items.length, 0))
const selectedItems = computed(() => labItems.value.filter(item => selected.value.includes(item.itemId)))

function labSampleTypeKey(value) {
  const sampleType = String(value || '').toLowerCase()
  if (sampleType.includes('血') || sampleType.includes('blood')) return 'blood'
  if (sampleType.includes('尿') || sampleType.includes('urine')) return 'urine'
  if (sampleType.includes('粪') || sampleType.includes('便') || sampleType.includes('stool')) return 'stool'
  if (sampleType.includes('微生物') || sampleType.includes('病原') || sampleType.includes('痰') || sampleType.includes('拭子') || sampleType.includes('micro')) return 'microbiology'
  if (sampleType.includes('病理') || sampleType.includes('组织') || sampleType.includes('pathology')) return 'pathology'
  if (sampleType.includes('其他') || sampleType.includes('体液') || sampleType.includes('other')) return 'other'
  return ['blood', 'urine', 'stool', 'microbiology', 'pathology', 'other'].includes(sampleType) ? sampleType : ''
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
      fetchLabItems(),
      fetchDoctorPatientQueue(),
    ])
    labItems.value = normalizeLabItems(items)
    queuePatients.value = queue
    await refreshExistingOrders()
  } catch (e) {
    console.error('Failed to load lab data', e)
    loadError.value = '检验项目加载失败，暂不能开单，请刷新后重试。'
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
    const orders = await fetchDoctorLabOrders({
      patientId: patient.patientId,
      registrationId: patient.registrationId || route.query.registrationId,
    })
    if (requestId === existingOrderRequest) existingOrders.value = orders
  } catch (e) {
    if (requestId === existingOrderRequest) console.warn('Failed to load existing lab orders', e)
  } finally {
    if (requestId === existingOrderRequest) loadingExistingOrders.value = false
  }
}

function normalizeLabItems(items) {
  if (!Array.isArray(items)) return []
  return items.map(item => ({
    ...item,
    itemId: Number(item.itemId ?? item.id),
    itemName: String(item.itemName || item.name || item.labItemName || '').trim(),
    sampleType: item.sampleType || item.specimenType || item.type || '',
  })).filter(item => Number.isFinite(item.itemId) && item.itemName)
}

async function submitOrder() {
  if (loadingItems.value || availableItemCount.value === 0 || selected.value.length === 0) return
  if (submitting.value) return
  submitting.value = true
  submitError.value = ''
  try {
    await createLabOrder({
      registrationId: currentPatient.value?.registrationId || 0,
      patientId: currentPatient.value?.patientId || 0,
      itemIds: selected.value,
      clinicalDiagnosis: routeDiagnosis || currentPatient.value?.chiefComplaint || '',
      purpose: notes.value || '常规检查',
      remark: notes.value || undefined,
    })
    const query = new URLSearchParams({ patientId: String(currentPatient.value?.patientId || selectedPatientId.value) })
    if (currentPatient.value?.registrationId) query.set('registrationId', String(currentPatient.value.registrationId))
    router.push({ path: '/results/lab', query: Object.fromEntries(query.entries()) })
  } catch (e) {
    console.error('Failed to create lab order', e)
    const message = e instanceof Error ? e.message : ''
    submitError.value = message.includes('已开立该检验项目')
      ? '该检验项目已为本次挂号开立，请在检验结果或检验列表查看。'
      : (message || '检验开单失败，请重试')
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
.lab-checkbox:has(input:disabled) { opacity: .62; }
.lab-checkbox:has(input:disabled) .lab-card-content { cursor: not-allowed; }
.existing-order-hint { display: block; margin-top: 3px; color: var(--muted); font-style: normal; font-size: 10px; }
.order-toolbar { display: flex; align-items: center; gap: 10px; margin-bottom: 16px; }
.search-field { position: relative; display: flex; align-items: center; flex: 1; min-width: 180px; }
.search-field input { width: 100%; padding: 9px 32px 9px 10px; border: 1px solid var(--border); border-radius: 7px; background: var(--surface); color: var(--fg); outline: none; font-size: 12px; }
.search-field input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px var(--accent-soft); }
.search-field > span:last-child { position: absolute; right: 10px; color: var(--muted); font-size: 17px; line-height: 1; }
.text-button { border: 0; background: transparent; color: var(--accent); cursor: pointer; font-size: 11px; white-space: nowrap; }
.visible-count { color: var(--muted); font-size: 11px; white-space: nowrap; }
.filtered-empty { padding: 20px; border: 1px dashed var(--border); border-radius: 8px; color: var(--muted); text-align: center; font-size: 12px; }

.lab-group-block { margin-bottom: 20px; }
.lab-group-block:last-child { margin-bottom: 0; }
.lab-group-title { font: 600 14px/1 var(--font-body); margin-bottom: 10px; padding-bottom: 8px; border-bottom: 1px solid var(--border); display: flex; align-items: center; gap: 8px; }
.lab-group-count { font: 400 11px/1 var(--font-body); color: var(--muted); }
.lab-checkbox label { display: flex; align-items: flex-start; gap: 9px; min-height: 62px; box-sizing: border-box; }
.lab-checkbox input { margin-top: 3px; accent-color: var(--accent); }
.lab-card-content { display: grid; gap: 4px; min-width: 0; }
.lab-card-content strong { font-size: 13px; font-weight: 600; }
.lab-card-content small { color: var(--muted); font-size: 10px; }
.order-empty { display: grid; place-items: center; gap: 6px; min-height: 150px; padding: 24px; border: 1px dashed var(--border); border-radius: 8px; color: var(--muted); text-align: center; font-size: 12px; }
.order-empty strong { color: var(--fg); font-size: 13px; }
.order-empty-error { color: var(--danger); border-color: color-mix(in oklch, var(--danger) 30%, var(--border)); background: var(--danger-soft); }
.lab-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 8px; }
.lab-checkbox label { font: 400 13px/1.4 var(--font-body); cursor: pointer; padding: 10px 12px; border: 1px solid var(--border); border-radius: 8px; transition: border-color 0.15s, background 0.15s; }
.lab-checkbox label:has(input:checked) { border-color: var(--accent); background: var(--accent-soft); }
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
