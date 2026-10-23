<template>
  <section class="section"><div class="container portal-stack">
    <div class="page-head"><h1 class="h1">预约详情</h1><p class="lead">查看您的就诊安排与最新候诊信息。</p></div>
    <div v-if="loading && !detail" class="portal-card portal-empty" role="status">正在加载预约信息…</div>
    <div v-if="error" class="portal-error" role="alert">{{ error }}<button class="btn btn-secondary" :disabled="loading" @click="load">重新加载</button></div>
    <div v-if="detail" class="portal-grid">
      <div class="portal-stack">
          <article class="portal-card"><div class="portal-card-head"><h2>就诊预约</h2><span class="portal-tag">{{ detail.statusText }}</span></div>
          <div class="portal-row"><div class="queue-number"><small>候诊号码</small><strong>{{ detail.queueNo || '待分配' }}</strong></div><div><h3>{{ detail.departmentName }} · {{ detail.doctorName }}</h3><p class="portal-muted">{{ detail.doctorTitle }}</p><p class="portal-muted">预约编号 {{ detail.registrationNo }}</p></div></div>
          <dl class="portal-data"><div><dt>就诊日期</dt><dd>{{ detail.visitDate }}</dd></div><div><dt>预约时段</dt><dd>{{ detail.visitTime }}</dd></div><div><dt>就诊人</dt><dd>{{ detail.patientName || '本人' }}</dd></div><div><dt>就诊地点</dt><dd>{{ detail.clinicRoom || '请以医院现场指引为准' }}</dd></div><div v-if="detail.feeAmount != null"><dt>挂号费用</dt><dd>¥{{ Number(detail.feeAmount).toFixed(2) }}</dd></div><div v-if="detail.paymentMethod"><dt>登记结算方式</dt><dd>{{ detail.paymentMethod }}（未发起扣款）</dd></div></dl>
          <p v-if="detail.symptomDescription" class="portal-muted">症状描述：{{ detail.symptomDescription }}</p>
          <div v-if="detail.status === 'PENDING'" class="portal-actions"><button class="btn btn-primary" :disabled="checkingIn || loading" @click="checkIn">{{ checkingIn ? '正在签到…' : '到院签到' }}</button><span class="portal-muted">请在医院现场确认后签到</span></div>
          <div v-if="detail.status === 'PENDING'" class="reschedule-box"><h3>需要调整时间？</h3><div class="reschedule-fields"><label>日期<input v-model="rescheduleDate" type="date" /></label><label>时段<input v-model="rescheduleTime" type="text" placeholder="如 09:30-10:00" /></label><button class="btn btn-secondary" :disabled="rescheduling || !rescheduleDate || !rescheduleTime" @click="reschedule">{{ rescheduling ? '正在提交…' : '提交改期' }}</button></div><p class="portal-muted">改期结果以医院后端号源为准，失败时不会改变原预约。</p></div>
        </article>
        <article class="portal-card"><div class="portal-card-head"><h2>就诊进度</h2><span class="portal-muted">{{ detail.status === 'CANCELLED' ? '预约已取消' : '以医院实际叫号为准' }}</span></div><ol class="visit-progress"><li v-for="(label, i) in progress" :key="label" :class="{ reached: i <= progressIndex }"><span>{{ i < progressIndex ? '✓' : i + 1 }}</span>{{ label }}</li></ol><p v-if="detail.createdAt" class="portal-muted" style="margin-top:20px">提交时间：{{ formatTime(detail.createdAt) }}</p></article>
        <article v-if="detail.status === 'PENDING' || detail.status === 'CHECKED_IN' || detail.status === 'IN_PROGRESS'" class="portal-card"><div class="portal-card-head"><h2>候诊动态</h2><button class="btn btn-secondary" :disabled="loading" @click="load">{{ loading ? '刷新中…' : '刷新' }}</button></div><div class="queue-metrics"><div><strong>{{ detail.queueAheadCount ?? '—' }}</strong><span>前方候诊人数</span></div><div><strong>{{ detail.estimatedWaitMinutes ?? '—' }} <small>分钟</small></strong><span>预计等待时间</span></div></div><p class="portal-muted">{{ detail.status === 'IN_PROGRESS' ? '当前正在就诊中。' : detail.status === 'CHECKED_IN' ? '已签到，请留意现场叫号。' : '估算会随实际接诊进度变化，请留意现场叫号。' }}</p><p class="portal-muted" v-if="updatedAt">最近更新 {{ updatedAt }}</p></article>
        <article class="portal-card"><h2>诊疗资料</h2><div class="portal-actions"><router-link to="/records/medical" class="btn btn-secondary">电子病历</router-link><router-link to="/records/prescriptions" class="btn btn-secondary">处方记录</router-link><router-link to="/records/test-results" class="btn btn-secondary">检查与检验</router-link></div><p class="portal-muted" style="margin-top:16px">医生完成并保存后，可在诊疗记录中查看对应资料。</p></article>
      </div>
      <aside class="portal-stack portal-sticky"><article class="portal-card"><h2>就诊须知</h2><ul class="visit-tips"><li>携带有效身份证件、医保凭证和相关既往病历。</li><li>按预约日期与时段到院，留意现场叫号。</li><li>检查前是否需要空腹等准备，请遵循医生或医院要求。</li></ul></article><article class="portal-card"><h2>预约管理</h2><router-link class="btn btn-secondary portal-wide" to="/records">查看全部预约</router-link><button v-if="detail.status === 'PENDING'" class="btn btn-ghost portal-wide cancel-button" :disabled="cancelling || loading" @click="cancel">{{ cancelling ? '正在取消…' : '取消本次预约' }}</button><p class="portal-muted" style="margin-top:12px">仅待就诊的预约可取消，取消后会释放号源。</p></article></aside>
    </div>
  </div></section>
</template>
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useRegistration } from '@/composables/useRegistration'
import type { RegistrationDetail } from '@/types'
const route = useRoute(), api = useRegistration()
const detail = ref<RegistrationDetail | null>(null), loading = ref(false), cancelling = ref(false), checkingIn = ref(false), rescheduling = ref(false), error = ref(''), updatedAt = ref('')
const rescheduleDate = ref(''), rescheduleTime = ref('')
const terminalStatus = computed(() => ['CANCELLED', 'NO_SHOW', 'SKIPPED'].includes(detail.value?.status || ''))
const progress = computed(() => terminalStatus.value ? ['预约提交', detail.value?.status === 'NO_SHOW' ? '爽约结束' : detail.value?.status === 'SKIPPED' ? '已跳过' : '预约取消'] : ['预约提交', '排队候诊', '医生接诊', '就诊完成'])
const progressIndex = computed(() => ({ PENDING:1, CHECKED_IN:2, IN_PROGRESS:2, COMPLETED:3, CANCELLED:1, NO_SHOW:1, SKIPPED:1 }[detail.value?.status || ''] ?? 0))
const formatTime = (value: string) => value.replace('T',' ').slice(0,16)
let requestId = 0
async function load() {
  const request = ++requestId; loading.value = true; error.value = ''
  const id = route.query.registrationId || sessionStorage.getItem('latestRegistrationId')
  try {
    if (!id || Array.isArray(id)) throw new Error('缺少预约编号，请从诊疗记录中重新进入。')
    const result = await api.getRegistrationDetail(id)
    if (request === requestId) { detail.value = result; updatedAt.value = new Date().toLocaleTimeString('zh-CN') }
  } catch (e) { if (request === requestId) error.value = e instanceof Error ? e.message : '获取预约失败，请重试。' }
  finally { if (request === requestId) loading.value = false }
}
async function cancel() {
  if (cancelling.value || !detail.value || detail.value.status !== 'PENDING') return
  try { await ElMessageBox.confirm('取消后将释放本次预约号源，是否继续？', '取消预约', { confirmButtonText:'确认取消', cancelButtonText:'保留预约', type:'warning' }) } catch { return }
  cancelling.value = true
  try { await api.cancelRegistration(detail.value.registrationId); await load() }
  catch (e) { error.value = e instanceof Error ? e.message : '取消失败，请刷新后重试。' }
  finally { cancelling.value = false }
}
async function checkIn() {
  if (checkingIn.value || !detail.value || detail.value.status !== 'PENDING') return
  checkingIn.value = true
  error.value = ''
  try { await api.checkInRegistration(detail.value.registrationId); await load() }
  catch (e) { error.value = e instanceof Error ? e.message : '签到失败，请稍后重试。' }
  finally { checkingIn.value = false }
}
async function reschedule() {
  if (rescheduling.value || !detail.value || detail.value.status !== 'PENDING') return
  rescheduling.value = true; error.value = ''
  try { await api.rescheduleRegistration(detail.value.registrationId, { visitDate: rescheduleDate.value, timeSlot: rescheduleTime.value }); await load() }
  catch (e) { error.value = e instanceof Error ? e.message : '改期失败，请稍后重试。' }
  finally { rescheduling.value = false }
}
watch(() => route.query.registrationId, () => { detail.value = null; void load() }, { immediate:true })
</script>
<style scoped>
.queue-number { background:#EDF7F1; color:var(--accent); padding:18px 22px; border-radius:12px; display:grid; text-align:center; gap:4px; min-width:120px; }.queue-number small { font-size:12px; }.queue-number strong { font-size:32px; }.visit-progress { list-style:none; padding:0; margin:0; display:flex; gap:12px; }.visit-progress li { flex:1; display:grid; justify-items:center; gap:12px; font-size:14px; color:var(--muted); text-align:center; }.visit-progress span { width:30px; height:30px; border-radius:50%; background:var(--bg); display:grid; place-items:center; }.visit-progress .reached { color:var(--accent); }.reached span { background:#E8F4EE; }.queue-metrics { display:grid; grid-template-columns:1fr 1fr; margin-bottom:20px; padding:20px; background:var(--bg); border-radius:10px; }.queue-metrics>div { display:grid; gap:8px; }.queue-metrics strong { color:var(--accent); font-size:32px; }.queue-metrics small,.queue-metrics span { font-size:13px; color:var(--muted); font-weight:400; }.visit-tips { padding-left:20px; font-size:14px; line-height:1.9; color:var(--muted); }.visit-tips li+li { margin-top:12px; }.cancel-button { color:var(--danger); margin-top:12px; }
.reschedule-box { margin-top:20px; padding-top:18px; border-top:1px solid var(--border); }.reschedule-box h3 { margin:0 0 12px; font-size:14px; }.reschedule-fields { display:flex; align-items:end; gap:10px; flex-wrap:wrap; }.reschedule-fields label { display:grid; gap:5px; font-size:12px; color:var(--muted); }.reschedule-fields input { min-height:34px; padding:6px 8px; border:1px solid var(--border); border-radius:6px; color:var(--fg); background:var(--surface); }
</style>
