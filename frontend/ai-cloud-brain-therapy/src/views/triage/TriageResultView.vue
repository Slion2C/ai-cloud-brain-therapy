<template>
  <section class="section">
    <div class="container stack" style="gap: var(--gap-lg);">
      <!-- 加载 -->
      <div v-if="loading" class="state-container">
        <div class="spinner" style="width:40px;height:40px;border-width:3px;"></div>
        <p style="color: var(--muted); margin-top: 16px;">加载分诊结果…</p>
      </div>

      <!-- 错误 -->
      <div v-else-if="error" class="state-container">
        <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <h2 class="h3" style="margin: 16px 0;">分诊结果加载失败</h2>
        <p class="lead" style="max-width: 400px;">{{ errorMessage }}</p>
        <div class="row" style="justify-content: center;">
          <button class="btn btn-primary" @click="retry">重新加载</button>
          <router-link to="/triage" class="btn btn-secondary">返回分诊</router-link>
        </div>
      </div>

      <!-- 分诊结果 -->
      <template v-else>
        <div class="page-head" v-animate>
          <nav class="breadcrumb" aria-label="breadcrumb">
            <a href="/">首页</a>
            <span class="sep">/</span>
            <a href="/triage">智能分诊</a>
            <span class="sep">/</span>
            <span class="current">分诊结果</span>
          </nav>
          <h1 class="h1">AI 分诊建议</h1>
          <p class="lead">基于您描述的症状，AI 给出以下分诊建议。</p>
        </div>

        <!-- 风险等级 -->
        <div class="card fade-in">
          <div class="risk-card">
            <div class="risk-badge" :class="riskLevelClass">{{ riskLabel }}</div>
            <div style="flex:1;">
              <h2 class="h3">{{ result?.recommendedDepartment || '全科医学科' }}</h2>
              <p style="color: var(--muted); font-size: 14px; margin-top: 4px;">{{ result?.basis || '系统暂未返回分析依据。' }}</p>
            </div>
          </div>
          <div class="disclaimer" style="margin-top: var(--gap-md);">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/>
            </svg>
            <span>{{ result?.attention || 'AI 推荐仅供参考。如病情紧急请拨打 120。' }}</span>
          </div>
          <p v-if="result?.evidenceSummary" class="evidence-note">
            AI 证据状态：{{ result.evidenceSummary.gate === 'READY_FOR_REVIEW' ? '已提供参考依据，仍需医生确认' : '需要医生进一步核对' }}；参考来源 {{ result.evidenceSummary.validSourceCount }} 条。
          </p>
        </div>

        <div v-if="result?.emergency" class="emergency-card fade-in" role="alert">
          <strong>需要尽快线下就医</strong>
          <p>{{ result.safetyMessage || '当前症状可能需要紧急评估，请立即拨打 120 或前往最近急诊。' }}</p>
          <a class="btn btn-danger" href="tel:120">拨打 120</a>
        </div>

        <!-- 推荐医生 -->
        <div class="fade-in">
          <div class="row-between" style="margin-bottom: var(--gap-md);">
            <h2 class="h3">推荐医生</h2>
          </div>
          <div class="doctor-grid">
            <div v-if="result?.recommendedDoctor" class="doctor-card">
              <div class="doc-header">
                <div class="doc-avatar">{{ result.recommendedDoctor[0] || '医' }}</div>
                <div>
                  <div class="doc-name">{{ result.recommendedDoctor }}</div>
                  <div class="doc-title">{{ result.recommendedDepartment || '全科医学科' }}</div>
                </div>
              </div>
              <div class="doc-meta">分诊依据：{{ result.evidence || result.basis }}</div>
              <div class="result-source">{{ result.doctorConfirmed ? '医生确认结果' : 'AI 辅助结果' }}<span v-if="result.generatedAt"> · {{ formatDate(result.generatedAt) }}</span></div>
              <div class="row-between" style="margin-top: var(--gap-sm);">
                <span class="badge badge-success">可选择挂号</span>
                <button class="btn btn-sm btn-outline-accent" @click="goRegistration">选择挂号</button>
              </div>
            </div>
            <div v-else class="doctor-card">
              <div class="doc-name">暂无推荐医生</div>
              <p style="font-size: 13px; color: var(--muted); margin-top: 8px;">当前科室暂无启用医生，仍可先选择科室挂号。</p>
            </div>
          </div>
        </div>

        <!-- 操作 -->
        <div class="fade-in" style="text-align: center; padding: var(--gap-lg) 0;">
          <button v-if="!result?.emergency" class="btn btn-primary btn-lg" style="margin-right: var(--gap-sm);" @click="goRegistration">接受推荐，去挂号 →</button>
          <router-link to="/triage" class="btn btn-secondary btn-lg">重新分诊</router-link>
        </div>
        <div style="text-align: center; padding-bottom: var(--gap-lg);">
          <router-link to="/" class="btn btn-ghost" style="font-size: 13px;">← 返回首页</router-link>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useTriage } from '@/composables/useTriage'
import type { TriageResult } from '@/types'

const { getTriageResult } = useTriage()

const router = useRouter()
const route = useRoute()
const loading = ref(true)
const error = ref(false)
const errorMessage = ref('')
const result = ref<TriageResult | null>(null)
function formatDate(value: string) { return value ? value.replace('T', ' ').slice(0, 16) : '' }

const riskLevelClass = computed(() => {
  const level = result.value?.riskLevel || ''
  if (level.includes('高')) return 'high'
  if (level.includes('中')) return 'medium'
  return 'low'
})

const riskLabel = computed(() => {
  return result.value?.riskLevel || '低风险'
})

function retry() {
  error.value = false
  errorMessage.value = ''
  loading.value = true
  loadResult()
}

function goRegistration() {
  const dept = result.value?.recommendedDepartment
  if (dept) {
    sessionStorage.setItem('triageDept', dept)
  }
  if (result.value?.recommendedDoctor) {
    sessionStorage.setItem('triageDoctor', result.value.recommendedDoctor)
  }
  if (result.value?.triageId && result.value.status === 'CONFIRMED') sessionStorage.setItem('triageBookingId', String(result.value.triageId))
  router.push('/registration')
}

async function loadResult() {
  const triageId = route.query.triageId || sessionStorage.getItem('latestTriageId')
  if (!triageId) {
    error.value = true
    errorMessage.value = '缺少分诊结果 ID，请返回智能分诊重新生成。'
    loading.value = false
    return
  }
  try {
    result.value = await getTriageResult(triageId as string)
    sessionStorage.setItem('latestTriageResult', JSON.stringify(result.value))
  } catch (loadError: any) {
    error.value = true
    errorMessage.value = loadError.message || '分诊结果查询失败'
  } finally {
    loading.value = false
  }
}

onMounted(loadResult)
</script>

<style scoped>
.state-container { text-align: center; padding: 80px 24px; display: flex; flex-direction: column; align-items: center; gap: var(--gap-md); }
.risk-card { display: flex; align-items: center; gap: var(--gap-lg); flex-wrap: wrap; }
.risk-badge { width: 100px; height: 100px; border-radius: 50%; display: grid; place-items: center; font-size: 18px; font-weight: 700; flex-shrink: 0; }
.risk-badge.low { background: var(--success-soft); color: var(--success); border: 3px solid var(--success); }
.risk-badge.medium { background: var(--warn-soft); color: var(--warn); border: 3px solid var(--warn); }
.risk-badge.high { background: var(--danger-soft); color: var(--danger); border: 3px solid var(--danger); }
.disclaimer { background: var(--warn-soft); border-radius: var(--radius); padding: 12px 18px; display: flex; align-items: flex-start; gap: var(--gap-sm); font-size: 13px; color: var(--warn); }
.emergency-card { padding: 18px 20px; border: 1px solid #e6a69a; border-radius: var(--radius-lg); background: #fff3f0; color: #8e382e; }
.emergency-card p { margin: 8px 0 14px; line-height: 1.6; }
.btn-danger { display: inline-flex; align-items: center; justify-content: center; padding: 9px 16px; border-radius: 8px; background: #b94d3d; color: #fff; font-weight: 600; }
.result-source { margin-top: 7px; color: var(--muted); font-size: 12px; }
.evidence-note { margin: 10px 0 0; color: var(--muted); font-size: 12px; }
.disclaimer svg { width: 18px; height: 18px; flex-shrink: 0; margin-top: 1px; }
.doctor-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: var(--gap-md); }
.doctor-card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 20px; }
.doc-header { display: flex; align-items: center; gap: var(--gap-sm); margin-bottom: var(--gap-sm); }
.doc-avatar { width: 44px; height: 44px; border-radius: 50%; background: var(--accent-bg); color: var(--accent); display: grid; place-items: center; font-size: 16px; font-weight: 600; }
.doc-name { font-weight: 600; font-size: 15px; }
.doc-title { font-size: 13px; color: var(--muted); }
.doc-meta { font-size: 12px; color: var(--muted); margin-bottom: var(--gap-sm); }

@media (max-width: 640px) {
  .risk-card { flex-direction: column; text-align: center; gap: var(--gap-md); }
  .risk-badge { width: 72px; height: 72px; font-size: 15px; }
  .doctor-grid { grid-template-columns: 1fr; }
  .doctor-card { padding: var(--gap-md); }
  .state-container { padding: 48px var(--gap-md); }
}
</style>
