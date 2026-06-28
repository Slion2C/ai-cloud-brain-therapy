<template>
  <section class="section">
    <div class="container">

      <!-- Header -->
      <div class="page-head" v-animate>
        <nav class="breadcrumb" aria-label="breadcrumb">
          <a href="/">首页</a>
          <span class="sep">/</span>
          <span class="current">在线挂号</span>
        </nav>
        <h1 class="h1">预约挂号</h1>
      </div>

      <!-- Loading -->
      <div v-if="pageLoading" class="loading-shell" v-animate>
        <div class="sk-item"><div class="sk-line w-60"></div></div>
        <div class="sk-item"><div class="sk-line w-40"></div></div>
        <div class="sk-item"><div class="sk-box h-120"></div></div>
        <div class="sk-item"><div class="sk-line w-30"></div></div>
      </div>

      <!-- Error -->
      <div v-else-if="pageError" class="section-surface state-error" v-animate>
        <svg width="44" height="44" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <h3 class="group-title" style="margin:var(--gap-md) 0 0;color:var(--fg);text-align:center;">加载失败</h3>
        <p style="color:var(--muted);font-size:14px;text-align:center;margin-bottom:var(--gap-md);">挂号信息获取失败，请检查网络后重试</p>
        <button class="btn btn-primary" @click="retryLoad">重新加载</button>
      </div>

      <!-- Steps: minimal text + underline -->
      <template v-else>
      <nav class="steps" v-animate>
        <span
          v-for="(label, i) in stepLabels"
          :key="i"
          class="step"
          :class="stepClass(i + 1)"
        >
          <svg v-if="currentStep > i + 1" class="step-ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3"><path d="M6 12l4 4 8-8"/></svg>
          {{ label }}
        </span>
      </nav>

      <!-- ═══ Step 1: 科室选择 ═══ -->
      <div v-show="currentStep === 1" v-animate>
        <div class="section-surface">
          <div class="dept-search">
            <svg class="s-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <circle cx="11" cy="11" r="8"/><path d="M21 21l-4.35-4.35"/>
            </svg>
            <input type="text" v-model="searchQuery" placeholder="搜索科室" />
          </div>

          <!-- Popular depts -->
          <div v-if="!searchQuery" class="quick-depts">
            <span class="quick-label">常用科室</span>
            <div class="quick-list">
              <button
                v-for="d in popularDepts"
                :key="d"
                class="quick-chip"
                :class="{ selected: selectedDept === d }"
                @click="selectDept(d)"
              >{{ d }}</button>
            </div>
          </div>

          <!-- Full dept list -->
          <div v-for="cat in filteredDepts" :key="cat.name" class="dept-group">
            <h3 class="group-title">{{ cat.name }}</h3>
            <div class="dept-list">
              <button
                v-for="d in cat.depts"
                :key="d.name"
                class="dept-row"
                :class="{ selected: selectedDept === d.name }"
                @click="selectDept(d.name)"
              >
                <span class="dept-name">{{ d.name }}</span>
                <span class="dept-sub">{{ d.sub }}</span>
                <span class="dept-count">{{ d.count }}</span>
              </button>
            </div>
          </div>

          <div v-if="filteredDepts.length === 0" class="state-empty">
            <p>未找到匹配的科室</p>
          </div>
        </div>

        <div class="step-foot">
          <span class="foot-hint" :class="{ active: selectedDept }">{{ selectedDept ? `已选 ${selectedDept}` : '请选择科室' }}</span>
          <button class="btn btn-primary" :disabled="!selectedDept" @click="goToStep(2)">下一步</button>
        </div>
      </div>

      <!-- ═══ Step 2: 医生排班 ═══ -->
      <div v-show="currentStep === 2" v-animate>
        <div class="section-surface">
          <!-- Week nav -->
          <div class="week-head">
            <button class="btn-ghost-sm" @click="changeWeek(-1)">← 上周</button>
            <span class="week-label">{{ weekLabel }}</span>
            <button class="btn-ghost-sm" @click="changeWeek(1)">下周 →</button>
          </div>

          <div class="week-grid">
            <button
              v-for="(d, i) in weekDates"
              :key="i"
              class="week-day"
              :class="{ today: isToday(d), past: isPast(d), selected: selectedDate === formatDateISO(d) }"
              :disabled="isPast(d)"
              @click="!isPast(d) && selectDate(formatDateISO(d))"
            >
              <span class="dow">{{ ['一','二','三','四','五','六','日'][i] }}</span>
              <span class="dom">{{ d.getDate() }}</span>
            </button>
          </div>

          <!-- No doctors -->
          <div v-if="filteredDoctors.length === 0" class="state-empty">
            <p>{{ selectedDept && selectedDate ? `${selectedDate} ${selectedDept} 暂无排班` : '暂无排班信息' }}</p>
          </div>

          <!-- Doctor list -->
          <div v-else class="doc-section">
            <div class="doc-section-head">
              <h3 class="group-title">可预约医生</h3>
              <span class="doc-count">{{ filteredDoctors.length }} 位</span>
            </div>
            <div class="doc-list">
              <div v-for="doc in filteredDoctors" :key="doc.doctorId" class="doc-row">
                <div class="doc-avatar">{{ doc.name[0] }}</div>
                <div class="doc-head">
                  <span class="doc-name">{{ doc.name }}</span>
                  <span class="doc-title">{{ doc.title }} · {{ doc.departmentName }}</span>
                </div>
                <div class="doc-side">
                  <span class="doc-remain">{{ getRemaining(doc) }}</span>
                </div>
                <div class="doc-slots">
                  <button
                    v-for="slot in getTimeSlots(doc)"
                    :key="slot"
                    class="slot-chip"
                    :class="{ selected: selectedDoctor?.doctorId === doc.doctorId && selectedDoctor?.time === slot }"
                    @click="selectDocSlot(doc, slot)"
                  >{{ slot }}</button>
                </div>
              </div>
            </div>
          </div>
        </div>

        <div class="step-foot">
          <button class="btn btn-secondary" @click="goToStep(1)">← 上一步</button>
          <span class="foot-hint" :class="{ active: selectedDoctor }">
            {{ selectedDoctor ? `已选 ${selectedDoctor.name} · ${selectedDoctor.time}` : '请选择医生和时间' }}
          </span>
          <button class="btn btn-primary" :disabled="!selectedDoctor" @click="goToStep(3)">下一步</button>
        </div>
      </div>

      <!-- ═══ Step 3: 确认挂号 ═══ -->
      <div v-show="currentStep === 3" v-animate>
        <!-- 确认信息 -->
        <div class="section-surface">
          <h2 class="group-title">确认挂号信息</h2>
          <div class="confirm-grid">
            <div v-for="(f, i) in confirmFields" :key="i" class="confirm-cell">
              <span class="confirm-label">{{ f.label }}</span>
              <span class="confirm-value" :class="{ price: f.highlight }">{{ f.value }}</span>
            </div>
          </div>
        </div>

        <!-- 排队信息 -->
        <div class="section-surface">
          <h3 class="group-title">排队情况</h3>
          <div class="queue-line">
            <span>当前排队 <strong>{{ queueEstimate?.queueAheadCount ?? 0 }}</strong> 人</span>
            <span class="q-sep"></span>
            <span>预计等待 <strong>≈{{ queueEstimate?.estimatedWaitMinutes ?? 0 }} 分钟</strong></span>
          </div>
        </div>

        <!-- 病情描述 -->
        <div class="section-surface">
          <h3 class="group-title">病情描述</h3>
          <textarea v-model="symptomDesc" class="symptom-input" placeholder="请简要描述症状，帮助医生提前了解（选填）" rows="3"></textarea>
        </div>

        <!-- 支付方式 -->
        <div class="section-surface">
          <h3 class="group-title">支付方式</h3>
          <p class="payment-note">挂号费 <strong>¥{{ registrationFee.toFixed(2) }}</strong>（本平台不接入真实支付）</p>
          <div class="payment-row">
            <button
              v-for="p in paymentOptions"
              :key="p"
              class="payment-chip"
              :class="{ selected: paymentMethod === p }"
              @click="paymentMethod = p"
            >{{ p }}</button>
          </div>
        </div>

        <!-- Submit -->
        <div v-if="!submitted" class="submit-area">
          <p v-if="submitError" style="color:var(--danger);font-size:14px;margin:0;">{{ submitError }}</p>
          <button class="btn btn-primary btn-lg" :disabled="submitting" @click="submitRegistration">
            {{ submitting ? '提交中…' : '确认挂号' }}
          </button>
          <button class="btn btn-ghost" @click="goToStep(2)">← 返回修改</button>
        </div>

        <!-- 成功 -->
        <div v-else class="success-area" v-animate>
          <svg width="56" height="56" viewBox="0 0 24 24" fill="none" stroke="var(--success)" stroke-width="1.6">
            <circle cx="12" cy="12" r="10"/><path d="M9 12l2 2 4-4"/>
          </svg>
          <h2 class="h2">挂号成功</h2>
          <p class="lead">即将跳转详情页…</p>
        </div>
      </div>

    </template>

    </div>
  </section>
</template>

<script setup lang="ts">
// @ts-nocheck
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import type { Schedule } from '@/types'
import { useRegistration } from '@/composables/useRegistration'
const { getDepartmentList, getSchedules, getQueueEstimate, createRegistration, getRegistrationDetail } = useRegistration()

const router = useRouter()
const currentStep = ref(1)
const selectedDept = ref(null)
const selectedDepartmentId = ref(null)
const selectedDoctor = ref(null)
const selectedDate = ref(todayISO())
const searchQuery = ref('')
const currentWeekOffset = ref(0)
const paymentMethod = ref('医保支付')
const symptomDesc = ref('')
const submitted = ref(false)
const submitting = ref(false)
const submitError = ref('')
const pageLoading = ref(true)
const pageError = ref(false)
const departments = ref([])
const schedules = ref<Schedule[]>([])
const selectedSlotId = ref<number | null>(null)
const queueEstimate = ref(null)

const paymentOptions = ['医保支付', '微信支付', '支付宝', '自费']
const stepLabels = ['选择科室', '选择医生', '确认挂号']

// HARDCODED — 无后端 API（挂号费用）
const registrationFee = ref(20.00)

const popularDepts = computed(() => departments.value.slice(0, 6).map(d => d.name))

const filteredDepts = computed(() => {
  const source = departments.value.map(d => ({
    name: d.name,
    sub: d.description || '可预约门诊科室',
    count: '可预约'
  }))
  if (!searchQuery.value) return [{ name: '可预约科室', depts: source }]
  const q = searchQuery.value.toLowerCase()
  const matched = source.filter(d => d.name.toLowerCase().includes(q))
  return matched.length ? [{ name: '搜索结果', depts: matched }] : []
})

const filteredDoctors = computed(() => {
  // 从 schedules 中按 doctorId 合并排班，合并所有时段
  const map = new Map<number, any>()
  for (const s of schedules.value) {
    if (s.status !== 'OPEN') continue
    const existing = map.get(s.doctorId)
    const slots = s.slots.filter(slot => slot.enabled && slot.leftVisitCount > 0)
    if (existing) {
      // 合并时段
      existing.slots.push(...slots)
      existing.leftQuota = (existing.leftQuota || 0) + (s.leftQuota || 0)
    } else {
      map.set(s.doctorId, {
        scheduleId: s.scheduleId,
        doctorId: s.doctorId,
        name: s.doctorName,
        departmentId: s.departmentId,
        departmentName: s.departmentName,
        title: s.title,
        specialty: s.specialty,
        leftQuota: s.leftQuota,
        slots: [...slots],
      })
    }
  }
  return Array.from(map.values())
})

const weekDates = computed(() => {
  const t = new Date()
  const day = t.getDay() || 7
  const monday = new Date(t)
  monday.setDate(t.getDate() - (day - 1) + currentWeekOffset.value * 7)
  return Array.from({ length: 7 }, (_, i) => {
    const d = new Date(monday)
    d.setDate(monday.getDate() + i)
    return d
  })
})

const weekLabel = computed(() => {
  const d = weekDates.value
  if (!d.length) return ''
  return `${d[0].getMonth() + 1}/${d[0].getDate()} — ${d[6].getMonth() + 1}/${d[6].getDate()}`
})

const confirmFields = computed(() => [
  { label: '就诊科室', value: selectedDept.value || '—' },
  { label: '就诊医生', value: selectedDoctor.value ? `${selectedDoctor.value.name} ${selectedDoctor.value.title || ''}` : '—' },
  { label: '就诊日期', value: selectedDate.value || '—' },
  { label: '就诊时间', value: selectedDoctor.value?.time || '—' },
  { label: '挂号费', value: `¥${registrationFee.value.toFixed(2)}`, highlight: true },
  { label: '排队人数', value: queueEstimate.value ? `${queueEstimate.value.queueAheadCount} 人` : '查询中…' },
])

function stepClass(s) {
  if (s < currentStep.value) return 'done'
  if (s === currentStep.value) return 'active'
  return ''
}

async function goToStep(n) {
  if (n === 2 && selectedDepartmentId.value && schedules.value.length === 0) {
    await loadSchedules()
  }
  if (n === 3) {
    await loadQueueEstimate()
  }
  currentStep.value = n
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

async function selectDept(name) {
  const department = departments.value.find(d => d.name === name)
  selectedDept.value = department?.name || name
  selectedDepartmentId.value = department?.departmentId ?? null
  selectedDoctor.value = null
  selectedSlotId.value = null
  queueEstimate.value = null
  if (selectedDepartmentId.value) {
    await loadSchedules()
  }
}

async function selectDate(dateStr) {
  selectedDate.value = dateStr
  selectedDoctor.value = null
  selectedSlotId.value = null
  queueEstimate.value = null
  schedules.value = []
  if (selectedDepartmentId.value) {
    await loadSchedules()
  }
}

async function selectDocSlot(doc, time) {
  selectedDoctor.value = { ...doc, time }
  selectedSlotId.value = doc.slots.find(s => s.timeSlot === time)?.slotId ?? null
  await loadQueueEstimate()
}

function getTimeSlots(doc) {
  return doc.slots.map(s => s.timeSlot)
}

function getRemaining(doc) {
  if (doc.slots.length === 0) return '已满'
  if (doc.leftQuota != null) return `余 ${doc.leftQuota} 号`
  return `${doc.slots.length} 时段`
}

function todayISO() {
  const t = new Date()
  return `${t.getFullYear()}-${String(t.getMonth() + 1).padStart(2, '0')}-${String(t.getDate()).padStart(2, '0')}`
}

function formatDateISO(d) {
  if (typeof d === 'string') return d
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

function isToday(d) {
  const t = new Date()
  return d.getDate() === t.getDate() && d.getMonth() === t.getMonth() && d.getFullYear() === t.getFullYear()
}

function isPast(d) {
  const t = new Date()
  t.setHours(0, 0, 0, 0)
  return d < t
}

function changeWeek(delta) {
  currentWeekOffset.value += delta
  selectedDate.value = todayISO()
  selectedDoctor.value = null
  selectedSlotId.value = null
  queueEstimate.value = null
  schedules.value = []
  if (selectedDepartmentId.value) {
    loadSchedules()
  }
}

async function loadDepartments() {
  departments.value = await getDepartmentList()
}

async function loadSchedules() {
  if (!selectedDepartmentId.value || !selectedDate.value) return
  schedules.value = await getSchedules(selectedDepartmentId.value, selectedDate.value)
}

async function loadQueueEstimate() {
  if (!selectedDoctor.value || !selectedDate.value) return
  queueEstimate.value = await getQueueEstimate(
    selectedDoctor.value.doctorId,
    selectedDate.value,
    selectedDoctor.value.time
  )
}

function formatTime(value) {
  if (!value) return '—'
  return String(value).slice(11, 16)
}

async function submitRegistration() {
  if (!selectedDepartmentId.value || !selectedDoctor.value || !selectedDate.value) return
  submitting.value = true
  submitError.value = ''
  try {
    const registration = await createRegistration({
      departmentId: selectedDepartmentId.value,
      doctorId: selectedDoctor.value.doctorId,
      scheduleId: selectedDoctor.value.scheduleId,
      slotId: selectedSlotId.value ?? undefined,
      visitDate: selectedDate.value,
      timeSlot: selectedDoctor.value.time,
      symptomDescription: symptomDesc.value,
      paymentMethod: paymentMethod.value,
    })
    submitted.value = true
    sessionStorage.setItem('latestRegistrationId', String(registration.registrationId))
    setTimeout(() => router.push(`/registration/detail?registrationId=${registration.registrationId}`), 800)
  } catch (error) {
    submitError.value = error.message || '挂号提交失败'
  } finally {
    submitting.value = false
  }
}

async function retryLoad() {
  pageError.value = false
  pageLoading.value = true
  try {
    await loadDepartments()
    pageLoading.value = false
  } catch (error) {
    pageLoading.value = false
    pageError.value = true
  }
}

onMounted(async () => {
  try {
    await loadDepartments()
    pageLoading.value = false

    const triageDept = sessionStorage.getItem('triageDept')
    const oldDept = sessionStorage.getItem('selectedDoctor')
    const oldIsDept = sessionStorage.getItem('selectedIsDept') === 'true'

    if (triageDept) {
      await selectDept(triageDept)
      await goToStep(2)
    } else if (oldDept && oldIsDept) {
      await selectDept(oldDept)
    }

    sessionStorage.removeItem('triageDept')
    sessionStorage.removeItem('triageDoctor')
    sessionStorage.removeItem('selectedDoctor')
    sessionStorage.removeItem('selectedIsDept')
  } catch (error) {
    pageLoading.value = false
    pageError.value = true
  }
})
</script>

<style scoped>
/* ════════════════════════════════════
   Steps — minimal text + underline
   ════════════════════════════════════ */
.steps {
  display: flex;
  justify-content: center;
  gap: 28px;
  margin-bottom: var(--gap-xl);
}
.step {
  font-size: 14px;
  color: var(--muted);
  padding: 10px 0;
  border-bottom: 2px solid transparent;
  transition: color 0.15s, border-color 0.15s;
  line-height: 1;
  white-space: nowrap;
  cursor: default;
}
.step:hover {
  color: var(--fg);
}
.step.active {
  color: var(--accent);
  font-weight: 600;
  border-bottom-color: var(--accent);
}
.step.done {
  color: var(--success);
  border-bottom-color: var(--success);
}
.step-ico {
  width: 14px;
  height: 14px;
  vertical-align: -2px;
  margin-right: 2px;
}

/* ════════════════════════════════════
   Surface — shared container
   ════════════════════════════════════ */
.section-surface {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  padding: var(--gap-lg);
  margin-bottom: var(--gap-md);
}
.group-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--muted);
  margin-bottom: var(--gap-md);
  letter-spacing: 0.03em;
}

/* ═══ Step foot ═══ */
.step-foot {
  display: flex;
  align-items: center;
  gap: var(--gap-md);
  margin-top: var(--gap-md);
}
.foot-hint {
  margin-right: auto;
  font-size: 13px;
  color: var(--muted);
  transition: color 0.2s;
}
.foot-hint.active {
  color: var(--accent);
  font-weight: 500;
}

/* ════════════════════════════════════
   Search
   ════════════════════════════════════ */
.dept-search {
  position: relative;
  margin-bottom: var(--gap-lg);
}
.dept-search input {
  width: 100%;
  padding: 10px 14px 10px 38px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--bg);
  font-size: 14px;
  outline: none;
  transition: border-color 0.2s;
}
.dept-search input:focus {
  border-color: var(--accent);
}
.dept-search .s-icon {
  position: absolute;
  left: 12px;
  top: 50%;
  transform: translateY(-50%);
  width: 16px;
  height: 16px;
  color: var(--muted);
  pointer-events: none;
}

/* ════════════════════════════════════
   Quick dept chips
   ════════════════════════════════════ */
.quick-depts {
  margin-bottom: var(--gap-lg);
}
.quick-label {
  display: block;
  font-size: 12px;
  color: var(--muted);
  margin-bottom: var(--gap-sm);
}
.quick-list {
  display: flex;
  gap: var(--gap-sm);
  flex-wrap: wrap;
}
.quick-chip {
  padding: 6px 16px;
  border-radius: 999px;
  border: 1px solid var(--border);
  background: var(--bg);
  font-size: 13px;
  color: var(--muted);
  cursor: pointer;
  transition: all 0.2s;
}
.quick-chip:hover {
  border-color: var(--accent);
  color: var(--accent);
}
.quick-chip.selected {
  border-color: var(--fg);
  background: var(--fg-soft);
  color: var(--fg);
  font-weight: 500;
}

/* ════════════════════════════════════
   Dept list (no cards)
   ════════════════════════════════════ */
.dept-group {
  margin-bottom: var(--gap-lg);
}
.dept-group:last-child {
  margin-bottom: 0;
}
.dept-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.dept-row {
  display: flex;
  align-items: center;
  gap: var(--gap-sm);
  width: 100%;
  padding: 10px 12px;
  border: none;
  border-radius: var(--radius);
  background: transparent;
  font: inherit;
  font-size: 14px;
  text-align: left;
  cursor: pointer;
  transition: background 0.15s;
}
.dept-row:hover {
  background: var(--fg-soft);
}
.dept-row.selected {
  background: var(--accent-light);
}
.dept-name {
  font-weight: 500;
  color: var(--fg);
  min-width: 80px;
}
.dept-sub {
  flex: 1;
  font-size: 13px;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.dept-count {
  font-size: 12px;
  color: var(--muted);
  font-feature-settings: "tnum";
  flex-shrink: 0;
}

/* ════════════════════════════════════
   Week nav + grid
   ════════════════════════════════════ */
.week-head {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--gap-md);
  margin-bottom: var(--gap-md);
}
.week-label {
  font-size: 14px;
  font-weight: 500;
  min-width: 150px;
  text-align: center;
}
.btn-ghost-sm {
  padding: 6px 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--surface);
  color: var(--muted);
  font-size: 13px;
  cursor: pointer;
  transition: all 0.15s;
}
.btn-ghost-sm:hover {
  border-color: var(--muted);
  color: var(--fg);
}

.week-grid {
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: 6px;
  margin-bottom: var(--gap-md);
}
.week-day {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 10px 4px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--bg);
  cursor: pointer;
  transition: all 0.15s;
  font: inherit;
}
.week-day:hover:not(:disabled) {
  border-color: var(--accent);
}
.week-day .dow {
  font-size: 12px;
  font-weight: 500;
  color: var(--muted);
}
.week-day .dom {
  font-size: 14px;
  font-weight: 600;
  color: var(--fg);
}
.week-day.today {
  background: var(--accent-bg);
  border-color: var(--accent-soft);
}
.week-day.selected {
  border-color: var(--fg);
  background: var(--fg-soft);
}
.week-day.past {
  opacity: 0.35;
  cursor: not-allowed;
}
.week-day:disabled {
  opacity: 0.35;
  cursor: not-allowed;
}

/* ════════════════════════════════════
   Doctor list — grid layout
   ════════════════════════════════════ */
.doc-section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--gap-md);
}
.doc-section-head .group-title { margin-bottom: 0; }
.doc-count { font-size: 12px; color: var(--muted); }

.doc-list {
  display: flex;
  flex-direction: column;
}
.doc-row {
  display: grid;
  grid-template-columns: 40px 1fr auto;
  grid-template-rows: auto auto;
  gap: 4px 12px;
  padding: 14px 0;
  border-bottom: 1px solid var(--border);
  transition: background 0.15s;
}
.doc-row:last-child { border-bottom: none; }
.doc-row:hover { background: var(--fg-soft); margin: 0 calc(-1 * var(--gap-md)); padding: 14px var(--gap-md); border-radius: var(--radius); }

.doc-avatar {
  grid-row: 1 / 3;
  width: 40px; height: 40px;
  border-radius: 50%;
  background: var(--accent-bg);
  color: var(--accent);
  display: grid;
  place-items: center;
  font-size: 15px;
  font-weight: 600;
}

.doc-head {
  grid-column: 2;
  grid-row: 1;
  display: flex;
  align-items: baseline;
  gap: 8px;
  min-width: 0;
}
.doc-name {
  font-weight: 600;
  font-size: 15px;
  color: var(--fg);
  white-space: nowrap;
}
.doc-title {
  font-size: 13px;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.doc-side {
  grid-column: 3;
  grid-row: 1;
  display: flex;
  align-items: center;
  gap: 10px;
}
.doc-rating {
  font-size: 12px;
  color: var(--muted);
  white-space: nowrap;
}
.doc-remain {
  font-size: 13px;
  color: var(--accent);
  font-weight: 600;
  white-space: nowrap;
}

.doc-slots {
  grid-column: 2 / 4;
  grid-row: 2;
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  padding-top: 2px;
}
.slot-chip {
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid var(--border);
  background: var(--surface);
  font-size: 12px;
  color: var(--muted);
  cursor: pointer;
  transition: all 0.15s;
}
.slot-chip:hover {
  border-color: var(--accent);
  color: var(--accent);
}
.slot-chip.selected {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
  font-weight: 500;
}

/* ════════════════════════════════════
   Confirm
   ════════════════════════════════════ */
.confirm-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--gap-sm) var(--gap-lg);
}
.confirm-cell {
  padding: 8px 0;
}
.confirm-label {
  display: block;
  font-size: 12px;
  color: var(--muted);
  margin-bottom: 2px;
}
.confirm-value {
  font-size: 15px;
  font-weight: 500;
  color: var(--fg);
}
.confirm-value.price {
  color: var(--accent);
  font-weight: 700;
}

/* ═══ Queue — inline text (no hero-metric) ═══ */
.queue-line {
  display: flex;
  align-items: center;
  gap: var(--gap-sm);
  flex-wrap: wrap;
  font-size: 14px;
  color: var(--muted);
}
.queue-line strong {
  color: var(--fg);
  font-weight: 600;
}
.q-sep {
  width: 4px;
  height: 4px;
  border-radius: 50%;
  background: var(--border);
}
/* ═══ Symptom ═══ */
.symptom-input {
  width: 100%;
  padding: 10px 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius);
  background: var(--bg);
  font: inherit;
  font-size: 14px;
  outline: none;
  resize: vertical;
  transition: border-color 0.2s;
}
.symptom-input:focus {
  border-color: var(--accent);
}
/* ═══ Payment ═══ */
.payment-note {
  font-size: 13px;
  color: var(--muted);
  margin-bottom: var(--gap-md);
}
.payment-note strong {
  color: var(--fg);
}
.payment-row {
  display: flex;
  gap: var(--gap-sm);
  flex-wrap: wrap;
}
.payment-chip {
  padding: 8px 18px;
  border-radius: 999px;
  border: 1px solid var(--border);
  background: var(--bg);
  font-size: 13px;
  color: var(--muted);
  cursor: pointer;
  transition: all 0.15s;
}
.payment-chip:hover {
  border-color: var(--accent);
  color: var(--accent);
}
.payment-chip.selected {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
  font-weight: 500;
}

/* ════════════════════════════════════
   Submit / Success
   ════════════════════════════════════ */
.submit-area {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--gap-sm);
  padding: var(--gap-lg) 0;
}
.success-area {
  text-align: center;
  padding: 60px 0;
}
.success-area .h2 {
  margin: var(--gap-md) 0;
}

/* ═══ State empty ═══ */
.state-empty {
  text-align: center;
  padding: 32px 0;
  color: var(--muted);
  font-size: 14px;
}

/* ═══ Loading skeleton ═══ */
.loading-shell {
  display: flex;
  flex-direction: column;
  gap: var(--gap-lg);
  padding: var(--gap-lg) 0;
}
.sk-item {}
.sk-line {
  height: 14px;
  border-radius: 6px;
  background: linear-gradient(90deg, var(--fg-soft) 25%, var(--border) 50%, var(--fg-soft) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.4s ease-in-out infinite;
}
.sk-box {
  border-radius: var(--radius-lg);
  background: linear-gradient(90deg, var(--fg-soft) 25%, var(--border) 50%, var(--fg-soft) 75%);
  background-size: 200% 100%;
  animation: shimmer 1.4s ease-in-out infinite;
}
.w-60 { width: 60%; }
.w-40 { width: 40%; }
.w-30 { width: 30%; }
.h-120 { height: 120px; }
@keyframes shimmer {
  0% { background-position: 200% 0; }
  100% { background-position: -200% 0; }
}

/* ═══ State error ═══ */
.state-error {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 60px var(--gap-lg);
  text-align: center;
}

/* ════════════════════════════════════
   Responsive — 4 breakpoints
   ════════════════════════════════════ */
@media (max-width: 960px) {
  .dept-row {
    flex-wrap: wrap;
    gap: 2px;
  }
  .dept-name {
    min-width: auto;
  }
  .dept-sub {
    width: 100%;
    flex: none;
  }
  .confirm-grid {
    grid-template-columns: 1fr;
  }
  .doc-row {
    grid-template-columns: 36px 1fr;
    gap: 2px 10px;
    padding: 12px 0;
  }
  .doc-row:hover { margin: 0 calc(-1 * var(--gap-md)); padding: 12px var(--gap-md); }
  .doc-avatar { grid-row: 1 / 4; width: 36px; height: 36px; font-size: 14px; }
  .doc-side {
    grid-column: 2;
    grid-row: 2;
    justify-content: flex-start;
    gap: 10px;
  }
  .doc-slots {
    grid-column: 1 / 3;
    grid-row: 3;
    padding-top: 4px;
  }
}

@media (max-width: 640px) {
  .section-surface {
    padding: var(--gap-md);
  }
  .steps {
    gap: 12px;
  }
  .step {
    font-size: 13px;
    padding: 8px 0;
  }
  /* 周日期：横向滚动，保证每日触控面积 ≥44px */
  .week-grid {
    display: flex;
    gap: 6px;
    overflow-x: auto;
    -webkit-overflow-scrolling: touch;
    scrollbar-width: none;
    padding-bottom: 6px;
  }
  .week-grid::-webkit-scrollbar { display: none; }
  .week-day {
    flex: 0 0 52px;
    padding: 10px 4px;
  }
  .week-day .dom {
    font-size: 14px;
  }
  .step-foot {
    flex-wrap: wrap;
  }
  .foot-hint {
    order: 3;
    width: 100%;
    margin-right: 0;
  }
  .doc-row {
    grid-template-columns: 34px 1fr;
    gap: 2px 8px;
    padding: 12px 0;
  }
  .doc-row:hover { margin: 0 calc(-1 * var(--gap-md)); padding: 12px var(--gap-md); }
  .doc-avatar { grid-row: 1 / 4; width: 34px; height: 34px; font-size: 13px; }
  .doc-side { grid-column: 2; grid-row: 2; justify-content: flex-start; gap: 8px; }
  .doc-slots { grid-column: 1 / 3; grid-row: 3; padding-top: 4px; }
  .slot-chip { padding: 6px 12px; font-size: 13px; }
  .queue-line {
    flex-direction: column;
    align-items: flex-start;
    gap: 4px;
  }
  .q-sep {
    display: none;
  }
  .payment-chip { padding: 8px 14px; font-size: 13px; }
}

@media (max-width: 400px) {
  .steps {
    gap: 10px;
  }
  .step {
    font-size: 12px;
    padding-bottom: 6px;
  }
  .quick-chip {
    font-size: 12px;
    padding: 5px 12px;
  }
  .doc-avatar {
    width: 34px;
    height: 34px;
    font-size: 13px;
  }
  .slot-chip {
    font-size: 11px;
    padding: 3px 8px;
  }
}
</style>
