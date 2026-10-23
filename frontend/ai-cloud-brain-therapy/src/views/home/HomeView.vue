<template>
  <section class="section"><div class="container portal-stack">
    <div class="page-head"><h1 class="h1">{{ currentUser?.name || '您好' }}，欢迎回来</h1><p class="lead">从了解症状到安心就诊，每一步都在这里。</p></div>
    <div v-if="config.patientClinicalV2" class="status-strip" aria-label="当前医疗状态">
      <router-link v-for="card in statusCards" :key="card.title" :to="card.to" class="status-card" :class="{ danger: card.danger }">
        <span class="status-card-label">{{ card.title }}</span><strong>{{ card.value }}</strong><span class="status-card-note">{{ card.note }}</span>
      </router-link>
    </div>
    <div class="portal-grid">
      <div class="portal-stack">
        <article class="portal-card">
          <div class="portal-card-head"><h2>下一次就诊</h2><router-link class="portal-link" to="/records">全部预约 →</router-link></div>
          <div v-if="loading" class="portal-empty" role="status">正在获取就诊安排…</div>
          <div v-else-if="appointmentError" class="portal-error" role="alert">{{ appointmentError }}<button class="btn btn-secondary" @click="load">重试</button></div>
          <template v-else-if="upcoming">
            <div class="portal-row"><div class="portal-avatar">{{ upcoming.doctorName?.[0] }}</div><div><h3>{{ upcoming.doctorName }} <span class="portal-muted">{{ upcoming.departmentName }}</span></h3><span class="portal-tag">{{ upcoming.statusText }}</span></div></div>
            <dl class="portal-data"><div><dt>就诊日期</dt><dd>{{ upcoming.visitDate }}</dd></div><div><dt>预约时段</dt><dd>{{ upcoming.visitTime }}</dd></div><div><dt>候诊号码</dt><dd>{{ upcoming.queueNo || '待分配' }}</dd></div><div><dt>就诊提示</dt><dd>请按预约时间到院候诊</dd></div></dl>
            <router-link class="btn btn-primary" :to="{ path: '/registration/detail', query: { registrationId: upcoming.registrationId } }">查看预约与候诊信息 →</router-link>
          </template>
          <div v-else class="portal-empty"><p>当前没有待就诊的预约</p><router-link class="btn btn-primary" to="/registration">预约挂号</router-link></div>
        </article>
        <article class="portal-card"><div class="portal-card-head"><h2>最近诊疗记录</h2><router-link class="portal-link" to="/records/medical">查看病历 →</router-link></div>
          <div v-if="loading" class="portal-empty">正在获取记录…</div>
          <template v-else><router-link v-for="item in recent" :key="item.to" :to="item.to" class="recent-row"><span class="record-symbol">{{ item.symbol }}</span><div><h3>{{ item.title }}</h3><p class="portal-muted">{{ item.text }}</p></div><span class="portal-link">查看 →</span></router-link></template>
        </article>
      </div>
      <aside class="portal-stack">
        <article class="portal-card portal-soft"><span class="portal-tag">AI 就诊助手</span><h2 style="margin-top:16px">不知道挂哪个科？</h2><p class="portal-muted">描述您的不适，获取科室和医生建议，再决定如何预约。</p><router-link class="btn btn-primary portal-wide" to="/triage" style="margin-top:20px">开始智能分诊 →</router-link><p class="portal-muted" style="margin-top:12px">分诊建议供参考，以医生诊断为准。</p></article>
        <article class="portal-card"><h2>明确就诊方向</h2><p class="portal-muted">按科室、医生与日期选择合适号源。</p><router-link class="btn btn-secondary portal-wide" to="/registration" style="margin-top:16px">直接预约挂号</router-link></article>
        <article class="portal-card"><h2>关注日常健康</h2><div class="portal-stack"><router-link class="portal-link" to="/profile/health-trends">查看健康趋势 →</router-link><router-link class="portal-link" to="/profile/lifestyle">阅读健康建议 →</router-link><router-link class="portal-link" to="/profile/companion">打开健康副驾 →</router-link></div></article>
      </aside>
    </div>
    <article class="portal-card"><h2>您的就诊旅程</h2><ol class="journey"><li v-for="(step, index) in journey" :key="step.title"><span>{{ index + 1 }}</span><div><h3>{{ step.title }}</h3><p class="portal-muted">{{ step.text }}</p></div></li></ol></article>
  </div></section>
</template>
<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { storeToRefs } from 'pinia'
import { useAppStore } from '@/stores/useAppStore'
import { useRegistration } from '@/composables/useRegistration'
import { useRecords } from '@/composables/useRecords'
import type { RegistrationInfo } from '@/types'
import { config } from '@/config'
const { currentUser } = storeToRefs(useAppStore())
const { getRegistrationList } = useRegistration()
const records = useRecords()
const loading = ref(true), appointmentError = ref('')
const registrations = ref<RegistrationInfo[]>([])
const examReports = ref<any[]>([]), labReports = ref<any[]>([]), prescriptions = ref<any[]>([])
const recent = ref<Array<{ to: string; symbol: string; title: string; text: string }>>([])
const upcoming = computed(() => registrations.value.filter(r => ['PENDING', 'CHECKED_IN', 'IN_PROGRESS'].includes(r.status) && r.visitDate >= localDate()).sort((a,b) => (a.visitDate + a.visitTime).localeCompare(b.visitDate + b.visitTime))[0])
function localDate() { const d = new Date(); return `${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}-${String(d.getDate()).padStart(2,'0')}` }
const journey = [{ title:'了解症状', text:'智能分诊，了解就诊方向' }, { title:'预约医生', text:'选择合适的科室和时间' }, { title:'到院就诊', text:'查看预约，按时到院' }, { title:'诊后管理', text:'查阅记录，关注健康' }]
const statusCards = computed(() => [
  { title: '当前预约', value: upcoming.value ? (upcoming.value.statusText || '待就诊') : '暂无', note: upcoming.value ? `${upcoming.value.visitDate} · ${upcoming.value.queueNo || '待分配'}` : '查看预约安排', to: upcoming.value ? `/registration/detail?registrationId=${upcoming.value.registrationId}` : '/registration', danger: false },
  { title: '待查看报告', value: String([...examReports.value, ...labReports.value].length), note: '检查与检验结果', to: '/records/test-results', danger: false },
  { title: '危急值提醒', value: String([...examReports.value, ...labReports.value].filter(item => item.criticalFlag).length), note: '请及时联系医生', to: '/records/test-results', danger: [...examReports.value, ...labReports.value].some(item => item.criticalFlag) },
  { title: '处方状态', value: prescriptions.value[0]?.statusText || prescriptions.value[0]?.status || '暂无', note: prescriptions.value.length ? '查看用药说明' : '暂无处方', to: '/records/prescriptions', danger: false },
])
async function load() {
  loading.value = true; appointmentError.value = ''
  const results = await Promise.allSettled([getRegistrationList(), records.getMedicalRecordList(), records.getPrescriptionList(), records.getExamResultList(), records.getLabResultList()])
  const registrationResult = results[0]
  if (registrationResult.status === 'fulfilled') registrations.value = registrationResult.value
  else appointmentError.value = '暂时无法获取预约，请重试。'
  const medical = results[1], prescription = results[2], exam = results[3], lab = results[4]
  if (prescription.status === 'fulfilled') prescriptions.value = prescription.value
  if (exam.status === 'fulfilled') examReports.value = exam.value
  if (lab.status === 'fulfilled') labReports.value = lab.value
  recent.value = [
    { to:'/records/medical', symbol:'历', title:'电子病历', text:medical.status === 'rejected' ? '病历暂时无法加载，点击重试' : medical.value[0]?.diagnosis || '暂无电子病历' },
    { to:'/records/prescriptions', symbol:'方', title:'处方记录', text:prescription.status === 'rejected' ? '处方暂时无法加载，点击重试' : prescription.value[0]?.prescriptionNo || '暂无处方记录' },
    { to:'/records/test-results', symbol:'检', title:'检查与检验', text:exam.status === 'rejected' || lab.status === 'rejected' ? '部分报告暂时无法加载，点击查看' : `${exam.value.length} 份检查报告 · ${lab.value.length} 份检验报告` },
  ]
  loading.value = false
}
onMounted(load)
</script>
<style scoped>
.recent-row { display:flex; align-items:center; gap:16px; padding:20px 0; border-bottom:1px solid var(--border); }.recent-row:last-child { border:0; padding-bottom:0; }.recent-row>div { flex:1; }.recent-row h3 { font-size:15px; margin:0; }.record-symbol { background:var(--bg); width:42px; height:42px; border-radius:10px; display:grid; place-items:center; color:var(--accent); }.journey { list-style:none; display:grid; grid-template-columns:repeat(4,1fr); gap:24px; padding:0; margin:0; }.journey li { display:flex; gap:12px; }.journey li>span { background:#E8F4EE; color:var(--accent); border-radius:50%; width:30px; height:30px; display:grid; place-items:center; flex-shrink:0; }.journey h3 { font-size:15px; }@media(max-width:1100px){.journey{grid-template-columns:repeat(2,1fr)}}@media(max-width:500px){.journey{grid-template-columns:1fr}}
.status-strip { display:grid; grid-template-columns:repeat(4, 1fr); gap:12px; margin-bottom:22px; }
.status-card { display:grid; gap:6px; min-height:104px; padding:16px; border:1px solid var(--border); border-radius:10px; background:var(--surface); color:var(--fg); text-decoration:none; }
.status-card:hover { border-color:var(--accent); }
.status-card strong { font-size:24px; color:var(--accent); }
.status-card.danger { border-color:rgba(190,46,46,.45); background:rgba(190,46,46,.05); }
.status-card.danger strong { color:var(--danger); }
.status-card-label { font-size:13px; color:var(--muted); }.status-card-note { font-size:12px; color:var(--muted); }
@media(max-width:800px){.status-strip{grid-template-columns:repeat(2,1fr)}}
</style>
