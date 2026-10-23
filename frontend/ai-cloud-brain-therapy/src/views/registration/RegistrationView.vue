<template>
  <section class="section"><div class="container portal-stack">
    <div class="page-head"><h1 class="h1">预约挂号</h1><p class="lead">选择适合您的科室、医生和就诊时间。</p></div>
    <ol class="booking-steps"><li v-for="(label, index) in steps" :key="label" :class="{ active: step === index + 1, done: step > index + 1 }"><span>{{ step > index + 1 ? '✓' : index + 1 }}</span>{{ label }}</li></ol>
    <div v-if="recommendedDepartment" class="portal-card portal-soft">根据已确认的分诊建议，推荐 <strong>{{ recommendedDepartment }}</strong><template v-if="recommendedDoctor"> · {{ recommendedDoctor }}</template>。您仍可自行选择其他科室和医生。<template v-if="triageBookingId">分诊时的描述会随预约一起交给接诊医生。</template></div>
    <div class="portal-grid">
      <div class="portal-stack">
        <article v-if="step === 1" class="portal-card"><h2>选择就诊科室</h2><label class="portal-field">搜索科室<input class="portal-input" v-model="search" placeholder="输入科室名称" /></label>
          <div v-if="departmentsLoading" class="portal-empty" role="status">正在加载科室…</div>
          <div v-else-if="departmentError" class="portal-error" role="alert">{{ departmentError }}<button class="btn btn-secondary" @click="loadDepartments">重试</button></div>
          <div v-else class="department-grid"><button v-for="item in filteredDepartments" :key="item.id" class="department-option" :class="{ selected: department?.id === item.id }" :aria-pressed="department?.id === item.id" @click="chooseDepartment(item)"><strong>{{ item.name }}</strong><span>{{ item.description || '查看科室可预约医生' }}</span></button></div>
          <p v-if="!departmentsLoading && !departmentError && !filteredDepartments.length" class="portal-empty">没有找到匹配的科室</p>
        </article>
        <template v-if="step === 2">
          <article class="portal-card"><div class="portal-card-head"><h2>{{ department?.name }} · 选择医生与时间</h2><button class="btn btn-ghost" @click="step = 1">更换科室</button></div>
            <div class="portal-card-head"><h3>就诊日期</h3><div class="portal-row"><button class="btn btn-secondary" :disabled="week === 0" aria-label="上一周" @click="changeWeek(-1)">←</button><button class="btn btn-secondary" aria-label="下一周" @click="changeWeek(1)">→</button></div></div>
            <div class="date-strip"><button v-for="day in dates" :key="day" :class="{ selected: date === day }" :aria-pressed="date === day" @click="chooseDate(day)"><span>{{ new Date(day + 'T12:00:00').toLocaleDateString('zh-CN', { weekday:'short' }) }}</span><strong>{{ day.slice(5) }}</strong></button></div>
          </article>
          <div v-if="schedulesLoading" class="portal-card portal-empty" role="status">正在获取可预约号源…</div>
          <div v-else-if="scheduleError" class="portal-error" role="alert">{{ scheduleError }}<button class="btn btn-secondary" @click="loadSchedules">重试</button></div>
          <div v-else-if="!doctors.length" class="portal-card portal-empty">该日期暂无可预约号源，请选择其他日期或科室。</div>
          <article v-for="item in doctors" v-else :key="item.doctorId" class="portal-card"><div class="portal-row"><div class="portal-avatar">{{ item.doctorName[0] }}</div><div><h3>{{ item.doctorName }} <span class="portal-muted">{{ item.title }}</span></h3><span v-if="item.doctorName === recommendedDoctor" class="portal-tag">分诊推荐</span><p class="portal-muted">{{ item.specialty || '暂无专长介绍' }}</p></div></div>
            <div class="slot-grid"><button v-for="itemSlot in item.slots" :key="itemSlot.slotId" :class="{ selected: slot?.slotId === itemSlot.slotId }" :aria-pressed="slot?.slotId === itemSlot.slotId" @click="chooseSlot(item, itemSlot)"><strong>{{ itemSlot.timeSlot || `${itemSlot.slotStartTime}-${itemSlot.slotEndTime}` }}</strong><span>剩余 {{ itemSlot.leftVisitCount }} 个号源</span></button></div>
          </article>
        </template>
        <article v-if="step === 3" class="portal-card"><h2>确认预约信息</h2><dl class="portal-data"><div><dt>科室 / 医生</dt><dd>{{ department?.name }} / {{ doctor?.doctorName }}</dd></div><div><dt>就诊时间</dt><dd>{{ date }} {{ slotTime }}</dd></div></dl>
          <label class="portal-field">症状描述（选填）<textarea class="portal-input" v-model="symptom" rows="4" maxlength="1000" placeholder="描述主要不适与持续时间，便于医生了解您的情况"></textarea></label>
          <label class="portal-field">费用结算方式登记<select class="portal-input" v-model="paymentMethod"><option>自费</option><option>医保支付</option><option>微信支付</option><option>支付宝</option></select></label><p class="portal-muted" style="margin-top:12px">此处仅登记结算方式，不会发起扣款。实际费用以医院确认为准。</p>
          <div v-if="submitError" class="portal-error" role="alert" style="margin-top:16px">{{ submitError }}</div>
        </article>
      </div>
      <aside class="portal-card portal-sticky"><h2>预约信息</h2><dl class="summary-data"><dt>就诊科室</dt><dd>{{ department?.name || '待选择' }}</dd><dt>就诊医生</dt><dd>{{ doctor?.doctorName || '待选择' }}</dd><dt>就诊日期</dt><dd>{{ date }}</dd><dt>预约时段</dt><dd>{{ slotTime || '待选择' }}</dd></dl>
        <div v-if="slot" class="portal-soft queue-preview"><p v-if="estimateLoading">正在估算候诊情况…</p><template v-else-if="estimate"><p>当前该时段待诊 {{ estimate.queueAheadCount }} 人</p><p class="portal-muted">估计候诊 {{ estimate.estimatedWaitMinutes }} 分钟，以现场叫号为准。</p></template><p v-else class="portal-muted">暂时无法获取候诊估算，不影响预约。</p></div>
        <hr class="portal-rule"/><p class="portal-muted">提交前请核对就诊日期与时间。</p>
        <button v-if="step < 3" class="btn btn-primary portal-wide" style="margin-top:20px" :disabled="step === 1 ? !department : !slot || schedulesLoading" @click="next">下一步 →</button>
        <button v-else class="btn btn-primary portal-wide" style="margin-top:20px" :disabled="submitting || !slot" @click="submit">{{ submitting ? '正在提交…' : '确认预约' }}</button>
        <button v-if="step > 1" class="btn btn-ghost portal-wide" :disabled="submitting" @click="step--">上一步</button>
      </aside>
    </div>
  </div></section>
</template>
<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useRegistration } from '@/composables/useRegistration'
import { dateAfter, groupSchedules, type BookingDoctor, type BookingSlot } from '@/utils/booking'
import type { Department, QueueEstimate } from '@/types'
const api = useRegistration(), router = useRouter()
const steps = ['选择科室', '选择医生与时间', '确认预约']
const step = ref(1), search = ref(''), week = ref(0), date = ref(dateAfter(0))
const departments = ref<Department[]>([]), department = ref<Department | null>(null)
const doctors = ref<BookingDoctor[]>([]), doctor = ref<BookingDoctor | null>(null), slot = ref<BookingSlot | null>(null)
const departmentsLoading = ref(false), schedulesLoading = ref(false), submitting = ref(false), estimateLoading = ref(false)
const departmentError = ref(''), scheduleError = ref(''), submitError = ref(''), symptom = ref(''), paymentMethod = ref('自费')
const estimate = ref<QueueEstimate | null>(null)
const recommendedDepartment = sessionStorage.getItem('triageDept') || '', recommendedDoctor = sessionStorage.getItem('triageDoctor') || ''
const triageBookingId = Number(sessionStorage.getItem('triageBookingId')) || undefined
const filteredDepartments = computed(() => departments.value.filter(d => d.enabled !== false && d.name.includes(search.value.trim())))
const dates = computed(() => Array.from({length:7}, (_,i) => dateAfter(week.value * 7 + i)))
const slotTime = computed(() => slot.value ? slot.value.timeSlot || `${slot.value.slotStartTime}-${slot.value.slotEndTime}` : '')
let scheduleRequest = 0, estimateRequest = 0
function clearSelection() { doctor.value = null; slot.value = null; estimate.value = null; estimateRequest++; estimateLoading.value = false }
function chooseDepartment(value: Department) { department.value = value; clearSelection(); doctors.value = []; scheduleRequest++ }
function chooseDate(value: string) { date.value = value; void loadSchedules() }
function changeWeek(offset: number) { week.value = Math.max(0, week.value + offset); chooseDate(dateAfter(week.value * 7)) }
async function loadDepartments() {
  departmentsLoading.value = true; departmentError.value = ''
  try { departments.value = await api.getDepartmentList() } catch { departmentError.value = '科室加载失败，请重试。' } finally { departmentsLoading.value = false }
}
async function loadSchedules() {
  if (!department.value) return
  const request = ++scheduleRequest; clearSelection(); doctors.value = []; schedulesLoading.value = true; scheduleError.value = ''
  try { const schedules = await api.getSchedules(department.value.id, date.value); if (request === scheduleRequest) doctors.value = groupSchedules(schedules, recommendedDoctor) }
  catch { if (request === scheduleRequest) scheduleError.value = '号源加载失败，请重试。' }
  finally { if (request === scheduleRequest) schedulesLoading.value = false }
}
async function chooseSlot(value: BookingDoctor, selected: BookingSlot) {
  doctor.value = value; slot.value = selected; estimate.value = null; estimateLoading.value = true
  const request = ++estimateRequest
  try { const result = await api.getQueueEstimate(value.doctorId, date.value, slotTime.value); if (request === estimateRequest) estimate.value = result }
  catch { /* Selection remains available when estimation fails. */ }
  finally { if (request === estimateRequest) estimateLoading.value = false }
}
function next() { if (step.value === 1 && department.value) { step.value = 2; void loadSchedules() } else if (step.value === 2 && slot.value) step.value = 3 }
async function submit() {
  if (submitting.value || !department.value || !doctor.value || !slot.value) return
  submitting.value = true; submitError.value = ''
  try {
    const result = await api.createRegistration({ departmentId: department.value.id, doctorId: doctor.value.doctorId, scheduleId: slot.value.scheduleId, slotId: slot.value.slotId, visitDate: date.value, timeSlot: slotTime.value, symptomDescription: symptom.value.trim(), paymentMethod: paymentMethod.value, triageId: triageBookingId })
    sessionStorage.setItem('latestRegistrationId', String(result.registrationId))
    sessionStorage.removeItem('triageDept'); sessionStorage.removeItem('triageDoctor'); sessionStorage.removeItem('triageBookingId')
    await router.push({path:'/registration/detail', query:{registrationId:result.registrationId}})
  } catch (error) { submitError.value = error instanceof Error ? error.message : '预约失败，请重新选择号源后重试。' }
  finally { submitting.value = false }
}
onMounted(async () => { await loadDepartments(); const recommended = departments.value.find(d => d.enabled !== false && d.name === recommendedDepartment); if (recommended) { chooseDepartment(recommended); next() } })
</script>
<style scoped>
.booking-steps { display:flex; list-style:none; padding:20px 24px; margin:0; background:white; border:1px solid var(--border); border-radius:12px; gap:24px; }.booking-steps li { flex:1; display:flex; align-items:center; gap:12px; color:var(--muted); font-size:14px; }.booking-steps span { display:grid; place-items:center; border-radius:50%; width:30px; height:30px; background:var(--bg); flex-shrink:0; }.booking-steps .active,.booking-steps .done { color:var(--accent); font-weight:600; }.booking-steps .active span { background:var(--accent); color:white; }.department-grid { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:12px; margin-top:24px; }.department-option,.slot-grid button,.date-strip button { background:white; border:1px solid var(--border); border-radius:8px; padding:14px; cursor:pointer; color:var(--fg); font:inherit; }.department-option { text-align:left; }.department-option span,.slot-grid span { display:block; font-size:12px; color:var(--muted); margin-top:8px; }.selected { background:#EDF7F1!important; border-color:var(--accent)!important; color:var(--accent)!important; }.date-strip { display:grid; grid-template-columns:repeat(7,minmax(0,1fr)); gap:8px; }.date-strip button { padding:12px 4px; display:grid; gap:10px; font-size:13px; }.slot-grid { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:12px; margin-top:20px; }.slot-grid strong { font-size:14px; }.summary-data { display:grid; grid-template-columns:100px 1fr; gap:18px 8px; font-size:14px; }.summary-data dt { color:var(--muted); }.summary-data dd { margin:0; text-align:right; }.queue-preview { padding:16px; border-radius:8px; margin-top:20px; font-size:14px; }@media(max-width:600px){.booking-steps{gap:10px;padding:16px 10px}.booking-steps li{gap:6px;font-size:12px}.booking-steps span{width:24px;height:24px}.department-grid,.slot-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.date-strip{gap:3px}.date-strip button{font-size:11px}}
</style>
