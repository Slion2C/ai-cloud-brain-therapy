<template>
  <div class="order-page">
    <div class="content-header fade-in">
      <h2>检查 / 检验申请</h2>
      <p>从旧入口进入时仍使用统一项目目录，提交前请核对患者和申请目的</p>
    </div>

    <div class="section-card mb-md">
      <div class="create-bar">
        <div class="create-avatar">{{ currentPatient?.patientName?.[0] || '患' }}</div>
        <div class="create-info">
          <div class="create-name">{{ currentPatient?.patientName || '--' }} <span class="create-meta">{{ currentPatient?.gender }} · {{ currentPatient?.age }} 岁</span></div>
          <div class="create-complaint">主诉：{{ currentPatient?.chiefComplaint || '未记录' }}</div>
        </div>
        <div class="patient-switcher">
          <select v-model="selectedPatientId" class="switcher-select" aria-label="选择患者">
            <option v-for="patient in queuePatients" :key="patient.patientId" :value="patient.patientId">{{ patient.queueNo }} {{ patient.patientName }}</option>
          </select>
        </div>
      </div>
    </div>

    <div class="section-card order-card">
      <div class="order-heading">
        <div><div class="section-title">选择项目</div><p class="section-subtitle">可多选，目录与检查申请、检验申请页面保持一致</p></div>
        <div class="mode-switch" role="tablist" aria-label="申请类型">
          <button type="button" :class="{ active: activeType === 'exam' }" role="tab" :aria-selected="activeType === 'exam'" @click="activeType = 'exam'">检查</button>
          <button type="button" :class="{ active: activeType === 'lab' }" role="tab" :aria-selected="activeType === 'lab'" @click="activeType = 'lab'">检验</button>
        </div>
      </div>

      <div class="section-body">
        <div v-if="loadingItems" class="order-empty" role="status">正在加载项目目录…</div>
        <div v-else-if="loadError" class="order-empty order-empty-error" role="alert">{{ loadError }}</div>
        <div v-else-if="availableItemCount === 0" class="order-empty" role="status"><strong>当前暂无可开{{ activeType === 'exam' ? '检查' : '检验' }}项目</strong><span>项目目录为空，暂不能提交申请。</span></div>
        <template v-else>
          <div class="order-toolbar">
            <label class="search-field"><span class="sr-only">搜索项目</span><input v-model="searchQuery" type="search" placeholder="搜索项目名称、分类" /><span aria-hidden="true">⌕</span></label>
            <button v-if="selected.length" type="button" class="text-button" @click="clearSelection">清空已选</button>
            <span class="visible-count">显示 {{ visibleItemCount }} / {{ availableItemCount }} 项</span>
          </div>
          <div v-if="visibleItemCount === 0" class="filtered-empty">没有匹配项目，请更换关键词。</div>
          <div v-for="group in filteredGroups" :key="group.key" class="item-group">
            <template v-if="group.items.length">
              <h4>{{ group.label }} <small>{{ group.items.length }} 项</small></h4>
              <div class="item-grid">
                <label v-for="item in group.items" :key="item.itemId" class="item-option">
                  <input v-model="selected" type="checkbox" :value="item.itemId" />
                  <span><strong>{{ item.itemName }}</strong><small>{{ item.category || '常规项目' }}<template v-if="activeType === 'lab' && item.sampleType"> · {{ item.sampleType }}</template><template v-if="item.price != null"> · ¥{{ item.price }}</template></small></span>
                </label>
              </div>
            </template>
          </div>
        </template>

        <div class="form-group notes-field">
          <label>申请目的 / 注意事项</label>
          <input v-model="notes" type="text" class="form-control" placeholder="如：排除肺部感染；注明特殊准备要求" />
        </div>
        <div v-if="selectedItems.length" class="selected-summary" aria-live="polite">
          <div class="selected-summary-head"><strong>本次已选</strong><span>{{ selectedItems.length }} 项</span></div>
          <div class="selected-tags"><button v-for="item in selectedItems" :key="item.itemId" type="button" :aria-label="'移除 ' + item.itemName" @click="removeSelected(item.itemId)">{{ item.itemName }} <span aria-hidden="true">×</span></button></div>
        </div>
      </div>

      <div class="form-footer">
        <span class="footer-status">{{ selected.length ? `已选择 ${selected.length} 项` : '请选择至少一个项目' }}</span>
        <button type="button" class="btn btn-secondary" @click="$router.back()">取消</button>
        <button type="button" class="btn btn-primary" :disabled="submitting || loadingItems || availableItemCount === 0 || selected.length === 0" @click="submitOrder">{{ submitting ? '提交中…' : '确认开单' }}</button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useDoctorOrder } from '@/composables/useDoctorOrder'
import { useDoctorPatient } from '@/composables/useDoctorPatient'

const route = useRoute()
const router = useRouter()
const { fetchExamItems, fetchLabItems, createExamOrder, createLabOrder } = useDoctorOrder()
const { fetchDoctorPatientQueue } = useDoctorPatient()

const activeType = ref(route.query.type === 'lab' ? 'lab' : 'exam')
const selectedPatientId = ref(Number(route.query.patientId) || 1)
const queuePatients = ref([])
const examItems = ref([])
const labItems = ref([])
const selectedExam = ref([])
const selectedLab = ref([])
const searchQuery = ref('')
const notes = ref('')
const submitting = ref(false)
const loadingItems = ref(true)
const loadError = ref('')

const currentPatient = computed(() => queuePatients.value.find(p => p.patientId === selectedPatientId.value) || queuePatients.value[0] || null)
const activeItems = computed(() => activeType.value === 'exam' ? examItems.value : labItems.value)
const selected = computed({ get: () => activeType.value === 'exam' ? selectedExam.value : selectedLab.value, set: value => { if (activeType.value === 'exam') selectedExam.value = value; else selectedLab.value = value } })
const availableItemCount = computed(() => activeItems.value.length)
const selectedItems = computed(() => activeItems.value.filter(item => selected.value.includes(item.itemId)))
const filteredGroups = computed(() => {
  const query = searchQuery.value.trim().toLowerCase()
  const groups = new Map()
  for (const item of activeItems.value) {
    if (query && ![item.itemName, item.category, item.sampleType].some(value => String(value || '').toLowerCase().includes(query))) continue
    const key = item.category || (activeType.value === 'exam' ? '其他检查' : '其他检验')
    if (!groups.has(key)) groups.set(key, { key, label: key, items: [] })
    groups.get(key).items.push(item)
  }
  return [...groups.values()]
})
const visibleItemCount = computed(() => filteredGroups.value.reduce((count, group) => count + group.items.length, 0))

watch([activeType, selectedPatientId], () => { searchQuery.value = ''; notes.value = ''; selectedExam.value = []; selectedLab.value = [] })

onMounted(async () => {
  try {
    const [exams, labs, queue] = await Promise.all([fetchExamItems(), fetchLabItems(), fetchDoctorPatientQueue()])
    examItems.value = normalizeItems(exams, 'exam')
    labItems.value = normalizeItems(labs, 'lab')
    queuePatients.value = queue
  } catch (error) {
    console.error('Failed to load order data', error)
    loadError.value = '项目目录加载失败，暂不能开单，请刷新后重试。'
  } finally { loadingItems.value = false }
})

function normalizeItems(items, type) {
  if (!Array.isArray(items)) return []
  return items.map(item => ({
    ...item,
    itemId: Number(item.itemId ?? item.id),
    itemName: String(item.itemName ?? item.name ?? (type === 'exam' ? item.examItemName : item.labItemName) ?? '').trim(),
    category: String(item.category ?? item.type ?? '').trim(),
    sampleType: String(item.sampleType ?? item.specimenType ?? '').trim(),
  })).filter(item => Number.isFinite(item.itemId) && item.itemName && item.enabled !== false && item.status !== 'inactive')
}
function clearSelection() { selected.value = [] }
function removeSelected(itemId) { selected.value = selected.value.filter(id => id !== itemId) }

async function submitOrder() {
  if (loadingItems.value || !selected.value.length || !currentPatient.value) return
  submitting.value = true
  try {
    const payload = { registrationId: currentPatient.value.registrationId || 0, patientId: currentPatient.value.patientId || 0, itemIds: selected.value, clinicalDiagnosis: currentPatient.value.chiefComplaint || '', purpose: notes.value || '常规申请', remark: notes.value || undefined }
    if (activeType.value === 'exam') {
      await createExamOrder(payload)
      router.push('/results/exam?patientId=' + selectedPatientId.value)
    } else {
      await createLabOrder(payload)
      router.push('/results/lab?patientId=' + selectedPatientId.value)
    }
  } catch (error) { console.error('Failed to create order', error) } finally { submitting.value = false }
}
</script>

<style scoped>
.create-bar { display:flex; align-items:center; gap:12px; padding:14px 20px; flex-wrap:wrap; }
.create-avatar { width:38px; height:38px; border-radius:50%; background:var(--accent-soft); color:var(--accent); display:grid; place-items:center; font-weight:600; flex-shrink:0; }
.create-info { flex:1; min-width:0; }.create-name { font-weight:600; display:flex; gap:5px; flex-wrap:wrap; }.create-meta,.create-complaint { color:var(--muted); font-size:12px; }.create-complaint { margin-top:3px; }
.patient-switcher { margin-left:auto; }.switcher-select { min-width:150px; padding:7px 10px; border:1px solid var(--border); border-radius:6px; background:var(--surface); color:var(--fg); }
.order-card { overflow:visible; }.order-heading { display:flex; align-items:flex-start; justify-content:space-between; gap:14px; padding:16px 20px 0; }.section-subtitle { margin-top:4px; color:var(--muted); font-size:11px; }
.mode-switch { display:flex; border:1px solid var(--border); border-radius:7px; overflow:hidden; }.mode-switch button { padding:7px 16px; border:0; background:var(--surface); color:var(--muted); cursor:pointer; }.mode-switch button.active { background:var(--accent); color:#fff; }
.order-toolbar { display:flex; align-items:center; gap:10px; margin-bottom:16px; }.search-field { position:relative; display:flex; flex:1; }.search-field input { width:100%; padding:9px 30px 9px 10px; border:1px solid var(--border); border-radius:7px; background:var(--surface); color:var(--fg); }.search-field>span:last-child { position:absolute; right:10px; top:8px; color:var(--muted); }.text-button { border:0; background:transparent; color:var(--accent); cursor:pointer; }.visible-count { color:var(--muted); font-size:11px; white-space:nowrap; }
.item-group { margin-bottom:20px; }.item-group h4 { display:flex; gap:8px; align-items:center; padding-bottom:8px; border-bottom:1px solid var(--border); margin:0 0 10px; }.item-group h4 small { color:var(--muted); font-weight:400; }.item-grid { display:grid; grid-template-columns:repeat(auto-fill,minmax(220px,1fr)); gap:8px; }.item-option { display:flex; align-items:flex-start; gap:9px; min-height:62px; padding:10px 12px; border:1px solid var(--border); border-radius:8px; cursor:pointer; }.item-option:has(input:checked) { border-color:var(--accent); background:var(--accent-soft); }.item-option input { margin-top:3px; accent-color:var(--accent); }.item-option span { display:grid; gap:4px; min-width:0; }.item-option small { color:var(--muted); font-size:10px; }
.notes-field { margin-top:20px; }.selected-summary { margin-top:16px; padding:12px; border:1px solid var(--border); border-radius:8px; }.selected-summary-head { display:flex; justify-content:space-between; font-size:11px; color:var(--muted); }.selected-summary-head strong { color:var(--fg); }.selected-tags { display:flex; flex-wrap:wrap; gap:6px; margin-top:8px; }.selected-tags button { padding:5px 8px; border:1px solid var(--border); border-radius:999px; background:var(--surface); color:var(--fg); cursor:pointer; font-size:11px; }
.order-empty { display:grid; place-items:center; gap:6px; min-height:150px; padding:24px; border:1px dashed var(--border); border-radius:8px; color:var(--muted); text-align:center; }.order-empty strong { color:var(--fg); }.order-empty-error { color:var(--danger); }.filtered-empty { padding:20px; border:1px dashed var(--border); border-radius:8px; color:var(--muted); text-align:center; }.form-footer { position:sticky; bottom:0; z-index:2; display:flex; align-items:center; gap:10px; padding:14px 20px; border-top:1px solid var(--border); background:color-mix(in oklch,var(--surface) 94%,transparent); }.footer-status { margin-right:auto; color:var(--muted); font-size:11px; }
@media (max-width:700px) { .order-heading { flex-direction:column; }.order-toolbar { flex-wrap:wrap; }.search-field { flex-basis:100%; }.form-footer { flex-wrap:wrap; }.footer-status { flex-basis:100%; } }
</style>
