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
        <p class="lead" style="max-width: 400px;">AI 暂时无法完成分析，请稍后重试或返回重新分诊。</p>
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
              <h2 class="h3">呼吸内科</h2>
              <p style="color: var(--muted); font-size: 14px; margin-top: 4px;">根据症状分析，当前情况建议优先就诊呼吸内科。症状与上呼吸道感染表现吻合。</p>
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
            <span class="meta" style="font-size: 13px;">剩余号数实时更新</span>
          </div>
          <div class="doctor-grid">
            <div v-for="doc in doctors" :key="doc.name" class="doctor-card">
              <div class="doc-header">
                <div class="doc-avatar">{{ doc.name[0] }}</div>
                <div>
                  <div class="doc-name">{{ doc.name }}</div>
                  <div class="doc-title">{{ doc.title }}</div>
                </div>
              </div>
              <div class="doc-dept">{{ doc.dept }}</div>
              <div class="doc-tags">
                <span v-for="t in doc.tags" :key="t" class="tag">{{ t }}</span>
              </div>
              <div class="doc-meta">
                <span>⭐ {{ doc.rating }}</span>
                <span>从业 {{ doc.years }} 年</span>
              </div>
              <div class="row-between" style="margin-top: var(--gap-sm);">
                <span class="badge" :class="doc.available > 0 ? 'badge-success' : 'badge-neutral'">
                  {{ doc.available > 0 ? `余 ${doc.available} 号` : '已满' }}
                </span>
                <button
                  v-if="doc.available > 0"
                  class="btn btn-sm btn-outline-accent"
                  @click="goRegistration(doc.dept, doc.name)"
                >选择挂号</button>
                <button v-else class="btn btn-sm btn-ghost" disabled>已满</button>
              </div>
            </div>
          </div>
        </div>

        <!-- 选择其他科室 -->
        <div class="card fade-in">
          <h2 class="h3" style="margin-bottom: var(--gap-md);">选择其他科室</h2>
          <p style="font-size: 14px; color: var(--muted); margin-bottom: var(--gap-md);">您也可以手动选择其他科室进行挂号：</p>
          <div class="dept-grid">
            <div
              v-for="dept in allDepts"
              :key="dept"
              class="dept-chip"
              :class="{ recommended: dept === '呼吸内科' }"
              @click="goRegistration(dept)"
            >
              {{ dept }}
              <span v-if="dept === '呼吸内科'" style="font-size:11px;color:var(--accent);"> AI推荐</span>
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
          <button class="btn btn-primary btn-lg" style="margin-right: var(--gap-sm);" @click="goRegistration('呼吸内科')">接受推荐，去挂号 →</button>
          <router-link to="/triage" class="btn btn-secondary btn-lg">重新分诊</router-link>
        </div>
        <div style="text-align: center; padding-bottom: var(--gap-lg);">
          <router-link to="/" class="btn btn-ghost" style="font-size: 13px;">← 返回首页</router-link>
        </div>
      </template>
    </div>
  </section>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { mockDoctors, allDepts, mockAnalysis } from '@/composables/useTriage.js'

const router = useRouter()
const loading = ref(true)
const error = ref(false)
const doctors = ref(mockDoctors)
const analysis = ref(mockAnalysis)
const riskLevel = ref('low')
const riskLabel = ref('低风险')

function retry() {
  error.value = false
  loading.value = true
  setTimeout(() => {
    loading.value = false
  }, 1500)
}

function goRegistration(dept, doctor) {
  if (doctor) {
    sessionStorage.setItem('triageDept', dept)
    sessionStorage.setItem('triageDoctor', doctor)
  } else {
    sessionStorage.setItem('triageDept', dept)
    sessionStorage.removeItem('triageDoctor')
  }
  router.push('/registration')
}

onMounted(() => {
  setTimeout(() => {
    loading.value = false
  }, 2000)
})
</script>

<style scoped>
.state-container { text-align: center; padding: 80px 24px; display: flex; flex-direction: column; align-items: center; gap: var(--gap-md); }

.risk-card { display: flex; align-items: center; gap: var(--gap-lg); flex-wrap: wrap; }
.risk-badge { width: 100px; height: 100px; border-radius: 50%; display: grid; place-items: center; font-size: 18px; font-weight: 700; flex-shrink: 0; }
.risk-badge.low { background: var(--success-soft); color: var(--success); border: 3px solid var(--success); }
.risk-badge.medium { background: var(--warn-soft); color: var(--warn); border: 3px solid var(--warn); }
.risk-badge.high { background: var(--danger-soft); color: var(--danger); border: 3px solid var(--danger); }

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
