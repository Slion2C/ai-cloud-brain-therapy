<template>
  <div>
    <div class="content-header fade-in">
      <h2>检查申请</h2>
      <p>影像、功能、内镜、专科操作检查开单</p>
    </div>

    <div class="section-card mb-md">
      <div class="create-bar">
        <div class="create-avatar">{{ currentPatient.name?.[0] || '患' }}</div>
        <div class="create-info">
          <div class="create-name">{{ currentPatient.name }} <span class="create-meta">{{ currentPatient.gender }} · {{ currentPatient.age }} 岁</span></div>
          <div class="create-complaint">主诉: {{ currentPatient.complaint }}</div>
        </div>
        <div class="patient-switcher">
          <select class="switcher-select" v-model="selectedPatientId">
            <option v-for="p in mockPatients" :key="p.id" :value="p.id">
              {{ p.queNo }} {{ p.name }} ({{ p.gender }}/{{ p.age }})
            </option>
          </select>
          <svg class="switcher-chevron" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" width="12" height="12"><path d="M4 6l4 4 4-4"/></svg>
        </div>
      </div>
    </div>

    <div class="section-card">
      <div class="section-title">检查项目</div>
      <div class="section-body">
        <div v-for="(group, groupKey) in examGroups" :key="groupKey" class="exam-group-block">
          <h4 class="exam-group-title">{{ group.label }}
            <span class="exam-group-count">{{ group.items.length }} 项</span>
          </h4>
          <div class="exam-grid">
            <div v-for="item in group.items" :key="item.id" class="exam-checkbox">
              <label>
                <input type="checkbox" :value="item.id" v-model="selected" />
                <span class="exam-name">{{ item.name }}</span>
                <span class="exam-dept">{{ item.dept }}</span>
              </label>
            </div>
          </div>
        </div>
        <div class="form-group" style="margin-top:20px;">
          <label>检查目的 / 注意事项</label>
          <input type="text" class="form-control" v-model="notes" placeholder="如：急诊头颅 CT 排除脑出血" />
        </div>
      </div>
      <div class="form-footer">
        <button class="btn btn-secondary" @click="$router.back()">取消</button>
        <button class="btn btn-primary" @click="submitOrder" :disabled="selected.length === 0">
          {{ submitting ? '提交中...' : '确认开单' }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { mockPatients, EXAM_CATEGORIES } from '@/data/mockData'

const route = useRoute()
const router = useRouter()

const selectedPatientId = ref(Number(route.query.patientId) || 1)

const currentPatient = computed(() =>
  mockPatients.find(p => p.id === selectedPatientId.value) || mockPatients[0]
)

const examGroups = computed(() => ({
  imaging: { label: '一、影像类检查', items: EXAM_CATEGORIES.imaging },
  functional: { label: '二、功能检查', items: EXAM_CATEGORIES.functional },
  endoscopy: { label: '三、内镜微创检查', items: EXAM_CATEGORIES.endoscopy },
  procedure: { label: '四、专科操作类检查', items: EXAM_CATEGORIES.procedure },
}))

const selected = ref([])
const notes = ref('')
const submitting = ref(false)

watch(selectedPatientId, () => {
  selected.value = []
  notes.value = ''
})

function submitOrder() {
  if (selected.value.length === 0) return
  submitting.value = true
  setTimeout(() => {
    submitting.value = false
    router.push('/results/exam?patientId=' + selectedPatientId.value)
  }, 600)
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

.exam-group-block { margin-bottom: 20px; }
.exam-group-block:last-child { margin-bottom: 0; }
.exam-group-title { font: 600 14px/1 var(--font-body); margin-bottom: 10px; padding-bottom: 8px; border-bottom: 1px solid var(--border); display: flex; align-items: center; gap: 8px; }
.exam-group-count { font: 400 11px/1 var(--font-body); color: var(--muted); }
.exam-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: 8px; }
.exam-checkbox label { display: flex; align-items: center; gap: 6px; font: 400 13px/1.4 var(--font-body); cursor: pointer; padding: 8px 12px; border: 1px solid var(--border); border-radius: 8px; transition: border-color 0.15s, background 0.15s; flex-wrap: wrap; }
.exam-checkbox label:has(input:checked) { border-color: var(--accent); background: var(--accent-soft); }
.exam-name { font-weight: 500; }
.exam-dept { font-size: 11px; color: var(--muted); margin-left: auto; }
.form-footer { padding: 14px 20px; border-top: 1px solid var(--border); display: flex; gap: 10px; justify-content: flex-end; }
</style>
