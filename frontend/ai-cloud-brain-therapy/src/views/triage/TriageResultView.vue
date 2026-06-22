<template>
  <section class="section">
    <div class="container stack" style="gap: var(--gap-lg);">
      <!-- 加载状态 -->
      <div v-if="loading" class="state-container">
        <div class="spinner" style="width:40px;height:40px;border-width:3px;"></div>
        <p style="color: var(--muted); margin-top: 16px;">AI 正在分析您的分诊信息，请稍候…</p>
      </div>

      <!-- 错误状态 -->
      <div v-else-if="error" class="state-container">
        <svg width="48" height="48" viewBox="0 0 24 24" fill="none" stroke="var(--danger)" stroke-width="1.6">
          <circle cx="12" cy="12" r="10"/><path d="M12 8v4M12 16h.01"/>
        </svg>
        <h2 class="h3" style="margin: 16px 0;">分诊分析失败</h2>
        <p class="lead" style="max-width: 400px;">{{ errorMessage || 'AI 暂时无法完成分析，请稍后重试或返回重新分诊。' }}</p>
        <div class="row" style="justify-content: center;">
          <button class="btn btn-primary" @click="retry">重新分析</button>
          <router-link to="/triage" class="btn btn-secondary">返回分诊</router-link>
        </div>
      </div>

      <!-- 分诊结果内容 -->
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
            <div class="risk-badge" :class="riskLevel">{{ riskLabel }}</div>
            <div style="flex:1;">
              <h2 class="h3">{{ result?.recommendedDepartment?.name || '全科医学科' }}</h2>
              <p style="color: var(--muted); font-size: 14px; margin-top: 4px;">{{ result?.reason || '系统暂未返回分析依据。' }}</p>
              <div class="ai-flags">
                <span :class="['flag', result?.modelUsed ? 'flag-success' : 'flag-neutral']">
                  {{ result?.modelUsed ? '真实模型' : '未使用真实模型' }}
                </span>
                <span :class="['flag', result?.mockUsed ? 'flag-warn' : 'flag-neutral']">
                  {{ result?.mockUsed ? 'Mock 降级' : '未降级' }}
                </span>
                <span :class="['flag', result?.ragUsed ? 'flag-success' : 'flag-neutral']">
                  {{ result?.ragUsed ? 'RAG 命中' : '未使用 RAG' }}
                </span>
              </div>
            </div>
          </div>
          <div class="disclaimer" style="margin-top: var(--gap-md);">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8">
              <circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/>
            </svg>
            <span>AI 推荐，仅供参考。最终诊断和治疗方案以医生判断为准。如病情紧急请拨打 120。</span>
          </div>
        </div>

        <!-- 推荐医生 -->
        <div class="fade-in">
          <div class="row-between" style="margin-bottom: var(--gap-md);">
            <h2 class="h3">推荐医生</h2>
            <span class="meta" style="font-size: 13px;">由后端分诊结果推荐</span>
          </div>
          <div class="doctor-grid">
            <div v-if="doctor" class="doctor-card">
              <div class="doc-header">
                <div class="doc-avatar">{{ doctor.name?.[0] || '医' }}</div>
                <div>
                  <div class="doc-name">{{ doctor.name }}</div>
                  <div class="doc-title">{{ doctor.title }}</div>
                </div>
              </div>
              <div class="doc-dept">{{ result?.recommendedDepartment?.name }}</div>
              <div class="doc-tags">
                <span v-for="t in doctorTags" :key="t" class="tag">{{ t }}</span>
              </div>
              <div class="doc-meta">
                <span>推荐规则：职称优先</span>
              </div>
              <div class="row-between" style="margin-top: var(--gap-sm);">
                <span class="badge badge-success">可选择挂号</span>
                <button class="btn btn-sm btn-outline-accent" @click="goRegistration(result?.recommendedDepartment?.name, doctor.name)">选择挂号</button>
              </div>
            </div>
            <div v-else class="doctor-card">
              <div class="doc-name">暂无推荐医生</div>
              <p style="font-size: 13px; color: var(--muted); margin-top: 8px;">当前科室暂无启用医生，仍可先选择科室挂号。</p>
            </div>
          </div>
        </div>

        <!-- 选择其他科室 -->
        <div class="card fade-in">
          <h2 class="h3" style="margin-bottom: var(--gap-md);">选择其他科室</h2>
          <p style="font-size: 14px; color: var(--muted); margin-bottom: var(--gap-md);">您也可以手动选择其他科室进行挂号：</p>
          <div class="dept-grid">
            <div
              v-for="dept in depts"
              :key="dept"
              class="dept-chip"
              :class="{ recommended: dept === result?.recommendedDepartment?.name }"
              @click="goRegistration(dept)"
            >
              {{ dept }}
              <span v-if="dept === result?.recommendedDepartment?.name" style="font-size:11px;color:var(--accent);"> AI推荐</span>
            </div>
          </div>
        </div>

        <!-- AI 分析依据 -->
        <div class="card fade-in">
          <h2 class="h3" style="margin-bottom: var(--gap-md);">AI 分析依据</h2>
          <div class="analysis-list">
            <div v-for="(item, i) in analysis" :key="i" class="analysis-item">
              <span class="dot"></span>
              <span>{{ item }}</span>
            </div>
          </div>
        </div>

        <!-- 操作 -->
        <div class="fade-in" style="text-align: center; padding: var(--gap-lg) 0;">
          <button class="btn btn-primary btn-lg" style="margin-right: var(--gap-sm);" @click="goRegistration(result?.recommendedDepartment?.name, doctor?.name)">接受推荐，去挂号 →</button>
          <router-link to="/triage" class="btn btn-secondary btn-lg">重新分诊</router-link>
        </div>
        <div style="text-align: center; padding-bottom: var(--gap-lg);">
          <router-link to="/" class="btn btn-ghost" style="font-size: 13px;">← 返回首页</router-link>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useTriage } from '@/composables/useTriage'

const { getTriageResult, allDepts: depts, init } = useTriage()

const router = useRouter()
const route = useRoute()
const loading = ref(true)
const error = ref(false)
const errorMessage = ref('')
const result = ref(null)
const riskLevel = ref('low')
const riskLabel = ref('低风险')

const doctor = computed(() => result.value?.recommendedDoctor || null)
const doctorTags = computed(() => {
  const specialty = doctor.value?.specialty
  if (!specialty) return ['智能分诊推荐']
  return specialty.split(/[、,，]/).filter(Boolean)
})
const analysis = computed(() => {
  if (!result.value) return []
  const suggestions = result.value.suggestions || []
  return [
    result.value.reason,
    `推荐科室：${result.value.recommendedDepartment?.name || '全科医学科'}`,
    `风险等级：${result.value.riskLevel}`,
    ...suggestions
  ].filter(Boolean)
})

function retry() {
  error.value = false
  errorMessage.value = ''
  loading.value = true
  loadResult()
}

function goRegistration(dept, doctor) {
  if (!dept) return
  if (doctor) {
    sessionStorage.setItem('triageDept', dept)
    sessionStorage.setItem('triageDoctor', doctor)
  } else {
    sessionStorage.setItem('triageDept', dept)
    sessionStorage.removeItem('triageDoctor')
  }
  router.push('/registration')
}

async function loadResult() {
  init()
  const triageId = route.query.triageId || sessionStorage.getItem('latestTriageId')
  if (!triageId) {
    error.value = true
    errorMessage.value = '缺少分诊结果 ID，请返回智能分诊重新生成。'
    loading.value = false
    return
  }
  try {
    result.value = await getTriageResult(triageId)
    riskLabel.value = result.value.riskLevel || '低风险'
    riskLevel.value = riskClass(result.value.riskLevel)
    sessionStorage.setItem('latestTriageResult', JSON.stringify(result.value))
  } catch (loadError) {
    error.value = true
    errorMessage.value = loadError.message || '分诊结果查询失败'
  } finally {
    loading.value = false
  }
}

function riskClass(level) {
  if (!level) return 'low'
  if (level.includes('高')) return 'high'
  if (level.includes('中')) return 'medium'
  return 'low'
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

.ai-flags { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
.flag { padding: 4px 10px; border-radius: 999px; font-size: 12px; border: 1px solid transparent; }
.flag-success { background: var(--success-soft); color: var(--success); border-color: var(--success); }
.flag-warn { background: var(--warn-soft); color: var(--warn); border-color: var(--warn); }
.flag-neutral { background: var(--fg-soft); color: var(--muted); border-color: var(--border); }

.disclaimer { background: var(--warn-soft); border-radius: var(--radius); padding: 12px 18px; display: flex; align-items: flex-start; gap: var(--gap-sm); font-size: 13px; color: var(--warn); }
.disclaimer svg { width: 18px; height: 18px; flex-shrink: 0; margin-top: 1px; }

.doctor-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: var(--gap-md); }
.doctor-card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 20px; transition: box-shadow 0.2s, border-color 0.15s; }
.doctor-card:hover { box-shadow: var(--shadow-md); border-color: var(--accent-soft); }
.doc-header { display: flex; align-items: center; gap: var(--gap-sm); margin-bottom: var(--gap-sm); }
.doc-avatar { width: 44px; height: 44px; border-radius: 50%; background: var(--accent-bg); color: var(--accent); display: grid; place-items: center; font-size: 16px; font-weight: 600; }
.doc-name { font-weight: 600; font-size: 15px; }
.doc-title { font-size: 13px; color: var(--muted); }
.doc-dept { font-size: 13px; color: var(--muted); margin-bottom: var(--gap-xs); }
.doc-meta { display: flex; gap: var(--gap-sm); font-size: 12px; color: var(--muted); margin-bottom: var(--gap-sm); }
.doc-tags { display: flex; flex-wrap: wrap; gap: 4px; }
.doc-tags .tag { padding: 2px 8px; background: var(--accent-soft); color: var(--accent); border-radius: 999px; font-size: 11px; }

.dept-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(180px, 1fr)); gap: var(--gap-sm); }
.dept-chip { padding: 10px 16px; border: 1px solid var(--border); border-radius: var(--radius); text-align: center; font-size: 14px; cursor: pointer; transition: all 0.15s; background: var(--surface); }
.dept-chip:hover { border-color: var(--accent); color: var(--accent); background: var(--accent-soft); }
.dept-chip.recommended { border-color: var(--accent); background: var(--accent-soft); color: var(--accent); font-weight: 500; }

.analysis-list { display: flex; flex-direction: column; gap: var(--gap-md); }
.analysis-item { display: flex; gap: var(--gap-sm); font-size: 14px; }
.analysis-item .dot { width: 6px; height: 6px; border-radius: 50%; background: var(--accent); flex-shrink: 0; margin-top: 8px; }
</style>
