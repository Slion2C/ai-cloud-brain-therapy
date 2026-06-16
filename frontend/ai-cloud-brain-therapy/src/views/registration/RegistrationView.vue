<template>
  <section class="section">
    <div class="container">
      <div style="margin-bottom: var(--gap-md);">
        <p class="eyebrow">在线挂号</p>
        <h1 class="h1">预约挂号</h1>
        <p class="lead">选择科室和医生，完成挂号预约。</p>
      </div>

      <!-- 步骤指示器 -->
      <div class="step-indicator">
        <div v-for="s in 3" :key="s" class="step-item" :class="stepClass(s)">
          <div class="circle">{{ s }}</div>
          <p>{{ ['选择科室', '选择医生', '确认挂号'][s - 1] }}</p>
        </div>
      </div>

      <!-- Step 1: 科室选择 -->
      <div v-show="currentStep === 1">
        <div class="card fade-in">
          <div class="dept-search">
            <svg class="search-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <circle cx="11" cy="11" r="8"/><path d="M21 21l-4.35-4.35"/>
            </svg>
            <input type="text" v-model="searchQuery" placeholder="搜索科室名称…" />
          </div>
          <div v-for="cat in filteredDepts" :key="cat.name" class="dept-category">
            <h3>{{ cat.name }}</h3>
            <div class="dept-list">
              <div
                v-for="d in cat.depts"
                :key="d.name"
                class="dept-item"
                :class="{ selected: selectedDept === d.name }"
                @click="selectDept(d.name)"
              >
                {{ d.name }}
                <span class="sub">{{ d.sub }}</span>
                <span class="count">{{ d.count }} 位医生</span>
              </div>
            </div>
          </div>
          <div v-if="filteredDepts.length === 0" class="empty-state">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="11" cy="11" r="8"/><path d="M21 21l-4.35-4.35"/></svg>
            <p>未找到匹配的科室</p>
          </div>
        </div>
        <div class="row" style="justify-content: flex-end; margin-top: var(--gap-md);">
          <span style="font-size:14px;color:var(--muted);margin-right:auto;">
            {{ selectedDept ? `已选：${selectedDept}` : '请选择一个科室' }}
          </span>
          <button class="btn btn-primary" :disabled="!selectedDept" @click="goToStep(2)">下一步</button>
        </div>
      </div>

      <!-- Step 2: 医生排班 -->
      <div v-show="currentStep === 2">
        <div class="card fade-in">
          <div class="week-nav">
            <button class="btn btn-ghost btn-sm" @click="changeWeek(-1)">← 上周</button>
            <span>{{ weekLabel }}</span>
            <button class="btn btn-ghost btn-sm" @click="changeWeek(1)">下周 →</button>
          </div>
          <div class="week-grid">
            <div
              v-for="(d, i) in weekDates"
              :key="i"
              class="week-day"
              :class="{
                today: isToday(d),
                past: isPast(d),
                selected: selectedDate === formatDateISO(d)
              }"
              @click="!isPast(d) && selectDate(formatDateISO(d))"
            >
              <div class="dow">{{ ['一','二','三','四','五','六','日'][i] }}</div>
              <div class="dom">{{ d.getMonth()+1 }}/{{ d.getDate() }}</div>
            </div>
          </div>

          <div v-if="filteredDoctors.length === 0" class="empty-state">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5">
              <rect x="3" y="4" width="18" height="18" rx="2"/><path d="M3 10h18"/>
            </svg>
            <p>{{ selectedDept ? `${selectedDept}暂无排班信息` : '暂无排班信息' }}</p>
          </div>

          <div v-else>
            <div class="row-between" style="margin-bottom: var(--gap-md);">
              <h3 class="h3">可预约医生</h3>
              <span class="meta">共 {{ filteredDoctors.length }} 位医生</span>
            </div>
            <div class="doc-schedule-list">
              <div v-for="doc in filteredDoctors" :key="doc.name" class="doc-schedule-item">
                <div class="doc-avatar">{{ doc.name[0] }}</div>
                <div class="doc-info">
                  <div class="name">{{ doc.name }}</div>
                  <div class="title">{{ doc.title }} · {{ doc.dept }}</div>
                  <div class="dept">⭐ {{ doc.rating }} · {{ doc.tags.join('、') }}</div>
                </div>
                <div class="slot-info">
                  <div class="time-slots">
                    <span
                      v-for="slot in getTimeSlots(doc)"
                      :key="slot"
                      class="badge badge-neutral time-slot"
                      :class="{ selected: selectedDoctor?.name === doc.name && selectedDoctor?.time === slot }"
                      @click="selectDocSlot(doc.name, slot)"
                    >{{ slot }}</span>
                  </div>
                  <span class="time">余 {{ getRemaining(doc) }} 号</span>
                </div>
              </div>
            </div>
          </div>
        </div>
        <div class="row-between" style="margin-top: var(--gap-md);">
          <button class="btn btn-secondary" @click="goToStep(1)">← 上一步</button>
          <span style="font-size:14px;color:var(--muted);">
            {{ selectedDoctor ? `已选：${selectedDoctor.name} · ${selectedDoctor.time}` : '请选择医生' }}
          </span>
          <button class="btn btn-primary" :disabled="!selectedDoctor" @click="goToStep(3)">下一步</button>
        </div>
      </div>

      <!-- Step 3: 确认挂号 -->
      <div v-show="currentStep === 3">
        <div class="card fade-in" style="margin-bottom: var(--gap-md);">
          <h2 class="h3" style="margin-bottom: var(--gap-md);">确认挂号信息</h2>
          <div class="confirm-summary">
            <div v-for="(field, i) in confirmFields" :key="i" class="confirm-field">
              <div class="label">{{ field.label }}</div>
              <div class="value" :class="{ 'price': field.highlight }">{{ field.value }}</div>
            </div>
          </div>
        </div>

        <div class="card fade-in" style="margin-bottom: var(--gap-md);">
          <h3 class="h3" style="margin-bottom: var(--gap-md);">排队信息</h3>
          <div class="queue-preview">
            <div><div class="qp-num">3</div><div class="qp-label">当前排队</div></div>
            <div><div class="qp-num">≈25min</div><div class="qp-label">预计等待</div></div>
            <div><div class="qp-num" style="color: var(--fg);">10:40</div><div class="qp-label">预计就诊</div></div>
          </div>
        </div>

        <div class="card fade-in" style="margin-bottom: var(--gap-md);">
          <h3 class="h3" style="margin-bottom: var(--gap-md);">病情描述</h3>
          <textarea v-model="symptomDesc" class="symptom-input" placeholder="请简要描述您的症状和就诊原因，帮助医生提前了解您的情况（选填）" rows="4"></textarea>
        </div>

        <div class="card fade-in" style="margin-bottom: var(--gap-md);">
          <h3 class="h3" style="margin-bottom: var(--gap-md);">支付方式</h3>
          <p style="font-size: 13px; color: var(--muted); margin-bottom: var(--gap-md);">
            挂号费：<strong style="color:var(--fg);">¥20.00</strong>（本平台不接入真实支付，以下为展示）
          </p>
          <div class="payment-options">
            <div
              v-for="p in paymentOptions"
              :key="p"
              class="payment-option"
              :class="{ selected: paymentMethod === p }"
              @click="paymentMethod = p"
            >{{ p }}</div>
          </div>
        </div>

        <div v-if="!submitted" class="fade-in" style="text-align: center;">
          <button class="btn btn-primary btn-lg" @click="submitRegistration">确认挂号</button>
          <div style="margin-top: var(--gap-sm);">
            <button class="btn btn-ghost" @click="goToStep(2)">← 返回修改</button>
          </div>
        </div>

        <!-- 提交成功 -->
        <div v-else style="text-align:center; padding: 60px 0;">
          <svg width="64" height="64" viewBox="0 0 24 24" fill="none" stroke="var(--success)" stroke-width="1.6">
            <circle cx="12" cy="12" r="10"/><path d="M9 12l2 2 4-4"/>
          </svg>
          <h2 class="h2" style="margin: var(--gap-md) 0;">挂号成功！</h2>
          <p class="lead" style="max-width:400px;margin:0 auto;">即将跳转到挂号详情页…</p>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { deptCategories, mockDoctorList } from '@/composables/useAppointment.js'

const router = useRouter()
const currentStep = ref(1)
const selectedDept = ref(null)
const selectedDoctor = ref(null)
const selectedDate = ref(null)
const searchQuery = ref('')
const currentWeekOffset = ref(0)
const paymentMethod = ref('医保支付')
const symptomDesc = ref('')
const submitted = ref(false)
const paymentOptions = ['医保支付', '微信支付', '支付宝', '自费']
const timeSlots = ['08:00', '08:30', '09:00', '09:30', '10:00', '10:30', '14:00', '14:30', '15:00']

const filteredDepts = computed(() => {
  if (!searchQuery.value) return deptCategories
  const q = searchQuery.value.toLowerCase()
  return deptCategories.map(cat => ({
    ...cat,
    depts: cat.depts.filter(d => d.name.toLowerCase().includes(q))
  })).filter(cat => cat.depts.length > 0)
})

const filteredDoctors = computed(() => {
  return mockDoctorList.filter(d => !selectedDept.value || d.dept === selectedDept.value)
})

const weekDates = computed(() => {
  const now = new Date()
  const day = now.getDay() || 7
  const monday = new Date(now)
  monday.setDate(now.getDate() - (day - 1) + currentWeekOffset.value * 7)
  const dates = []
  for (let i = 0; i < 7; i++) {
    const d = new Date(monday)
    d.setDate(monday.getDate() + i)
    dates.push(d)
  }
  return dates
})

const weekLabel = computed(() => {
  const dates = weekDates.value
  if (!dates.length) return ''
  return `${dates[0].getMonth()+1}月${dates[0].getDate()}日 - ${dates[6].getMonth()+1}月${dates[6].getDate()}日`
})

const confirmFields = computed(() => [
  { label: '就诊科室', value: selectedDept.value || '—' },
  { label: '就诊医生', value: selectedDoctor.value?.name || '—' },
  { label: '就诊日期', value: selectedDate.value || '—' },
  { label: '就诊时间', value: selectedDoctor.value?.time || '—' },
  { label: '挂号费', value: '¥20.00', highlight: true },
  { label: '就诊地点', value: `门诊楼 3 层 · ${selectedDept.value || ''}` },
])

function stepClass(s) {
  if (s < currentStep.value) return 'done'
  if (s === currentStep.value) return 'active'
  return ''
}

function goToStep(n) {
  currentStep.value = n
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

function selectDept(name) {
  selectedDept.value = name
}

function selectDate(dateStr) {
  selectedDate.value = dateStr
}

function selectDocSlot(name, time) {
  selectedDoctor.value = { name, time }
}

function getTimeSlots(doc) {
  const count = Math.floor(Math.random() * 5) + 1
  return timeSlots.slice(0, count)
}

function getRemaining(doc) {
  return Math.floor(Math.random() * 8) + 1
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
  selectedDate.value = null
  selectedDoctor.value = null
}

function submitRegistration() {
  submitted.value = true
  setTimeout(() => {
    router.push('/registration/detail')
  }, 1500)
}

onMounted(() => {
  const storedDoc = sessionStorage.getItem('selectedDoctor')
  const isDept = sessionStorage.getItem('selectedIsDept') === 'true'
  if (storedDoc && isDept) {
    selectedDept.value = storedDoc
  }
  sessionStorage.removeItem('selectedDoctor')
  sessionStorage.removeItem('selectedIsDept')
})
</script>

<style scoped>
/* Step Indicator */
.step-indicator { display: flex; align-items: flex-start; gap: 0; margin-bottom: var(--gap-xl); }
.step-item { flex: 1; text-align: center; position: relative; }
.step-item::after { content: ''; position: absolute; top: 16px; left: 50%; width: 100%; height: 2px; background: var(--border); z-index: 0; }
.step-item:last-child::after { display: none; }
.step-item .circle { width: 34px; height: 34px; border-radius: 50%; display: flex; align-items: center; justify-content: center; margin: 0 auto 8px; font-size: 14px; font-weight: 600; position: relative; z-index: 1; background: var(--border); color: var(--muted); transition: all 0.3s; }
.step-item.active .circle { background: var(--fg); color: white; box-shadow: 0 0 0 4px var(--fg-soft); }
.step-item.done .circle { background: var(--success); color: white; }
.step-item.done::after { background: var(--success); }
.step-item p { font-size: 13px; color: var(--muted); margin: 0; }
.step-item.active p { color: var(--fg); font-weight: 500; }
.step-item.done p { color: var(--success); }

/* Dept search */
.dept-search { position: relative; margin-bottom: var(--gap-lg); }
.dept-search input { width: 100%; padding: 12px 16px 12px 40px; border: 1px solid var(--border); border-radius: var(--radius); background: var(--surface); font-size: 14px; outline: none; transition: border-color 0.15s; }
.dept-search input:focus { border-color: var(--accent); }
.dept-search .search-icon { position: absolute; left: 14px; top: 50%; transform: translateY(-50%); color: var(--muted); width: 18px; height: 18px; pointer-events: none; }
.dept-category { margin-bottom: var(--gap-lg); }
.dept-category h3 { font-size: 13px; color: var(--muted); margin-bottom: var(--gap-sm); font-weight: 500; }
.dept-list { display: grid; grid-template-columns: repeat(auto-fill, minmax(160px, 1fr)); gap: var(--gap-sm); }
.dept-item { padding: 12px 16px; border: 1px solid var(--border); border-radius: var(--radius); text-align: center; font-size: 14px; cursor: pointer; transition: all 0.15s; background: var(--surface); }
.dept-item:hover { border-color: var(--accent); color: var(--accent); }
.dept-item.selected { border-color: var(--fg); background: var(--fg-soft); color: var(--fg); font-weight: 500; }
.dept-item .sub { display: block; font-size: 11px; color: var(--muted); margin-top: 2px; }
.dept-item .count { display: block; font-size: 11px; color: var(--muted); margin-top: 2px; }

/* Week */
.week-nav { display: flex; align-items: center; justify-content: center; gap: var(--gap-md); margin-bottom: var(--gap-lg); }
.week-nav span { font-size: 14px; font-weight: 500; }
.week-grid { display: grid; grid-template-columns: repeat(7, 1fr); gap: 6px; margin-bottom: var(--gap-lg); }
.week-day { text-align: center; padding: 10px 4px; border: 1px solid var(--border); border-radius: var(--radius); cursor: pointer; transition: all 0.15s; font-size: 13px; background: var(--surface); }
.week-day:hover { border-color: var(--accent); }
.week-day .dow { font-weight: 500; }
.week-day .dom { font-size: 11px; color: var(--muted); }
.week-day.today { background: var(--accent-bg); border-color: var(--accent-soft); }
.week-day.selected { border-color: var(--fg); background: var(--fg-soft); }
.week-day.past { opacity: 0.4; cursor: not-allowed; }

/* Doctor schedule */
.doc-schedule-list { display: flex; flex-direction: column; gap: var(--gap-md); }
.doc-schedule-item { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 18px 20px; display: flex; align-items: center; gap: var(--gap-md); transition: box-shadow 0.2s; }
.doc-schedule-item:hover { box-shadow: var(--shadow-sm); }
.doc-avatar { width: 44px; height: 44px; border-radius: 50%; background: var(--fg-soft); color: var(--muted); display: grid; place-items: center; font-size: 16px; font-weight: 600; flex-shrink: 0; }
.doc-info { flex: 1; min-width: 0; }
.doc-info .name { font-weight: 600; font-size: 15px; }
.doc-info .title { font-size: 13px; color: var(--muted); }
.doc-info .dept { font-size: 12px; color: var(--muted); margin-top: 2px; }
.slot-info { text-align: right; flex-shrink: 0; }
.time-slots { display: flex; gap: 4px; flex-wrap: wrap; max-width: 200px; justify-content: flex-end; }
.time-slot { cursor: pointer; }
.time-slot:hover { outline: 2px solid var(--accent); }
.time-slot.selected { background: var(--accent-soft); color: var(--accent); outline: 2px solid var(--accent); }
.time { font-size: 12px; color: var(--muted); display: block; margin-top: 4px; }

/* Confirm */
.confirm-summary { display: grid; grid-template-columns: 1fr 1fr; gap: var(--gap-md); }
@media (max-width: 600px) { .confirm-summary { grid-template-columns: 1fr; } }
.confirm-field { padding: 12px 0; }
.confirm-field .label { font-size: 12px; color: var(--muted); margin-bottom: 4px; }
.confirm-field .value { font-size: 15px; font-weight: 500; }
.confirm-field .value.price { color: var(--accent); font-weight: 700; }

.queue-preview { background: var(--accent-bg); border-radius: var(--radius-lg); padding: 20px; display: grid; grid-template-columns: repeat(3, 1fr); gap: var(--gap-md); text-align: center; }
.qp-num { font-size: 28px; font-weight: 700; font-family: var(--font-mono); color: var(--fg); }
.qp-label { font-size: 12px; color: var(--muted); margin-top: 4px; }

.symptom-input { width: 100%; padding: 12px 14px; border: 1px solid var(--border); border-radius: var(--radius); font-size: 14px; outline: none; background: var(--surface); resize: vertical; }
.symptom-input:focus { border-color: var(--accent); }

.payment-options { display: flex; gap: var(--gap-sm); flex-wrap: wrap; }
.payment-option { padding: 10px 18px; border: 1px solid var(--border); border-radius: var(--radius); font-size: 13px; cursor: pointer; transition: all 0.15s; background: var(--surface); }
.payment-option:hover { border-color: var(--accent); }
.payment-option.selected { border-color: var(--fg); background: var(--fg-soft); color: var(--fg); }
</style>
