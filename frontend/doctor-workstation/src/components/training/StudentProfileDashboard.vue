<template>
  <div class="student-profile">
    <header class="student-profile-header">
      <div>
        <span class="eyebrow">LEARNING PROFILE</span>
        <h1>学生个人中心</h1>
        <p>查看训练进度、继续完成案例，并管理排行榜显示的学生 ID。</p>
      </div>
      <button class="refresh-button" type="button" :disabled="dashboard.loading" title="刷新学习数据" @click="dashboard.load">
        <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
          <path d="M16.5 8A6.5 6.5 0 1 0 17 12" />
          <path d="M14 4h3v3" />
        </svg>
        {{ dashboard.loading ? '刷新中' : '刷新数据' }}
      </button>
    </header>

    <div v-if="dashboard.errors.profile" class="profile-alert" role="alert">
      <span class="alert-icon" aria-hidden="true">!</span>
      <span>学生资料加载失败：{{ dashboard.errors.profile }}</span>
      <button type="button" @click="dashboard.load">重试</button>
    </div>

    <section class="student-identity" aria-labelledby="student-identity-title">
      <div class="identity-main">
        <div class="identity-avatar" aria-hidden="true">{{ avatarChar }}</div>
        <div class="identity-copy">
          <div class="identity-name-row">
            <h2 id="student-identity-title">{{ displayName }}</h2>
            <span class="status-pill" :class="doctorInfo?.enabled === false ? 'offline' : 'online'">
              <i aria-hidden="true" />
              {{ doctorInfo?.enabled === false ? '账号已停用' : '账号正常' }}
            </span>
          </div>
          <p class="identity-role">实训学生 · 医学案例训练</p>
          <p class="identity-caption">登录账号 <strong class="mono">{{ doctorInfo?.username || '未读取' }}</strong> · 排行榜只显示学生 ID</p>
        </div>
      </div>
      <div class="identity-actions">
        <RouterLink class="primary-action" to="/training">继续实训</RouterLink>
        <button class="secondary-action" type="button" @click="$emit('logout')">退出账号</button>
      </div>
    </section>

    <section v-if="dashboard.loading" class="student-loading" aria-busy="true" aria-label="正在加载学习数据">
      <div v-for="index in 4" :key="index" class="loading-block" />
      <div class="loading-wide" />
    </section>

    <template v-else>
      <section class="student-metrics" aria-label="学习概览">
        <article class="metric-cell">
          <span>已完成案例</span>
          <strong>{{ dashboard.completedCount }}</strong>
          <small>共 {{ dashboard.publishedCount }} 个已发布案例</small>
        </article>
        <article class="metric-cell">
          <span>平均得分率</span>
          <strong>{{ formatRate(dashboard.avgRate) }}</strong>
          <small>按已完成案例计算</small>
        </article>
        <article class="metric-cell">
          <span>累计积分</span>
          <strong>{{ dashboard.points }}</strong>
          <small>完成案例后更新</small>
        </article>
        <article class="metric-cell">
          <span>当前排名</span>
          <strong>{{ formatRank(dashboard.rank) }}</strong>
          <small>{{ dashboard.inProgressCount ? `${dashboard.inProgressCount} 个案例进行中` : '继续训练提升排名' }}</small>
        </article>
      </section>

      <div class="student-dashboard-grid">
        <section class="dashboard-panel continue-panel" aria-labelledby="continue-title">
          <div class="panel-heading">
            <div>
              <span class="eyebrow">NEXT STEP</span>
              <h2 id="continue-title">继续学习</h2>
            </div>
            <span v-if="dashboard.errors.cases" class="panel-state">案例暂不可用</span>
          </div>
          <div v-if="dashboard.errors.cases" class="panel-empty">
            <strong>案例列表加载失败</strong>
            <p>{{ dashboard.errors.cases }}</p>
            <button class="text-action" type="button" @click="dashboard.load">重新加载</button>
          </div>
          <div v-else-if="dashboard.continueCase" class="continue-content">
            <div class="continue-icon" aria-hidden="true">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6">
                <path d="M5 4.5h10a3 3 0 0 1 3 3V20H8a3 3 0 0 1-3-3V4.5Z" />
                <path d="M8 20h10M8 8h6M8 12h6" />
              </svg>
            </div>
            <div class="continue-copy">
              <span class="case-status">{{ dashboard.continueCase.mode === 'continue' ? '进行中' : '推荐练习' }}</span>
              <h3>{{ dashboard.continueCase.title }}</h3>
              <p>{{ caseTypeLabel(dashboard.continueCase.caseType) }}<span v-if="dashboard.continueCase.difficulty"> · 难度 {{ dashboard.continueCase.difficulty }} 星</span></p>
            </div>
            <RouterLink class="panel-action" :to="continueHref">{{ continueLabel }}<span aria-hidden="true">→</span></RouterLink>
          </div>
          <div v-else class="panel-empty">
            <strong>还没有需要继续的案例</strong>
            <p>浏览已发布案例，选择一个开始训练。</p>
            <RouterLink class="text-action" to="/training">浏览案例</RouterLink>
          </div>
        </section>

        <section class="dashboard-panel recent-panel" aria-labelledby="recent-title">
          <div class="panel-heading">
            <div>
              <span class="eyebrow">RECENT WORK</span>
              <h2 id="recent-title">最近完成</h2>
            </div>
            <RouterLink class="panel-link" to="/training">查看全部</RouterLink>
          </div>
          <div v-if="dashboard.errors.cases" class="panel-empty compact">
            <strong>完成记录暂不可用</strong>
            <p>{{ dashboard.errors.cases }}</p>
          </div>
          <div v-else-if="recentCases.length" class="recent-list">
            <RouterLink v-for="item in recentCases" :key="item.id" class="recent-row" :to="trainingCaseRoute(item)">
              <span class="recent-main">
                <strong>{{ item.title }}</strong>
                <small>{{ caseTypeLabel(item.caseType) }} · {{ formatDate(item.submittedAt) }}</small>
              </span>
              <span class="recent-score">{{ formatRate(item.scoreRate) }}<small>{{ item.points ?? 0 }} 分</small></span>
            </RouterLink>
          </div>
          <div v-else class="panel-empty compact">
            <strong>还没有完成记录</strong>
            <p>完成第一个案例后，这里会显示你的训练结果。</p>
          </div>
        </section>

        <StudentIdEditor :profile="dashboard.profile" />

        <section class="dashboard-panel links-panel" aria-labelledby="links-title">
          <div class="panel-heading">
            <div>
              <span class="eyebrow">WORKSPACE</span>
              <h2 id="links-title">学习入口</h2>
            </div>
          </div>
          <div class="link-list">
            <RouterLink class="workspace-link" to="/training">
              <span class="link-icon" aria-hidden="true">▦</span>
              <span><strong>实训案例</strong><small>按类型浏览并开始作答</small></span>
              <b aria-hidden="true">→</b>
            </RouterLink>
            <RouterLink class="workspace-link" :to="{ path: '/training', query: { tab: 'board' } }">
              <span class="link-icon" aria-hidden="true">↗</span>
              <span><strong>排行榜</strong><small>查看积分和同学排名</small></span>
              <b aria-hidden="true">→</b>
            </RouterLink>
            <RouterLink class="workspace-link" :to="{ path: '/training', query: { tab: 'report' } }">
              <span class="link-icon" aria-hidden="true">▤</span>
              <span><strong>学习报告</strong><small>{{ reportLinkText }}</small></span>
              <b aria-hidden="true">→</b>
            </RouterLink>
          </div>
        </section>
      </div>
    </template>

    <section class="security-bar">
      <div>
        <span class="security-icon" aria-hidden="true">✓</span>
        <div>
          <strong>账号安全</strong>
          <p>退出后需要重新登录才能继续实训。</p>
        </div>
      </div>
      <button class="logout-button" type="button" @click="$emit('logout')">退出当前账号</button>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive } from 'vue'
import StudentIdEditor from '@/components/training/StudentIdEditor.vue'
import { useStudentDashboard } from '@/composables/useStudentDashboard'
import { trainingCaseRoute } from '@/types/training'
import type { DoctorInfo } from '@/types'
import type { TrainingCaseSummary } from '@/types/training'

defineEmits<{ logout: [] }>()

const props = defineProps<{ doctorInfo: DoctorInfo | null }>()
const dashboard = reactive(useStudentDashboard())
const recentCases = computed(() => dashboard.completedCases.slice(0, 3))
const displayName = computed(() => dashboard.profile?.displayName || props.doctorInfo?.name || '学生')
const avatarChar = computed(() => displayName.value.slice(0, 1) || '学')
const continueHref = computed(() => dashboard.continueCase ? dashboard.routeFor(dashboard.continueCase) : '/training')
const continueLabel = computed(() => dashboard.continueCase?.mode === 'continue' ? '继续作答' : '开始训练')
const reportLinkText = computed(() => dashboard.errors.report ? '报告数据暂不可用' : dashboard.report?.content ? '查看已生成的学习总结' : '查看训练统计与建议')

function formatRate(rate: number | null | undefined) {
  return rate == null ? '--' : `${Math.round(rate * 100)}%`
}

function formatRank(rank: number | null | undefined) {
  return rank == null ? '未上榜' : `第 ${rank} 名`
}

function formatDate(value: string | null) {
  if (!value) return '暂无日期'
  return new Intl.DateTimeFormat('zh-CN', { month: 'numeric', day: 'numeric' }).format(new Date(value))
}

function caseTypeLabel(type: TrainingCaseSummary['caseType']) {
  return ({ EXAM_FINDINGS: '检查判读', STAGED: '分阶段病例', LAB_READING: '检验判读' } as Record<TrainingCaseSummary['caseType'], string>)[type]
}

onMounted(() => { void dashboard.load() })
</script>

<style scoped>
.student-profile { max-width: 1180px; margin: 0 auto; padding-bottom: 24px; }
.student-profile-header { display: flex; align-items: flex-end; justify-content: space-between; gap: 16px; margin-bottom: 18px; }
.eyebrow { color: var(--muted); font: 600 10px/1.2 var(--font-mono); letter-spacing: .08em; }
.student-profile-header h1 { margin-top: 7px; font: 700 24px/1.2 var(--font-display); }
.student-profile-header p { margin-top: 6px; color: var(--muted); font-size: 12px; }
.refresh-button, .secondary-action, .logout-button { display: inline-flex; align-items: center; justify-content: center; gap: 7px; border: 1px solid var(--border); border-radius: 7px; background: var(--surface); padding: 8px 12px; color: var(--fg); font-size: 12px; cursor: pointer; }
.refresh-button svg { width: 15px; height: 15px; }
.refresh-button:disabled { cursor: wait; opacity: .6; }
.refresh-button:focus-visible, .secondary-action:focus-visible, .logout-button:focus-visible, .panel-action:focus-visible, .text-action:focus-visible, .panel-link:focus-visible, .workspace-link:focus-visible, .primary-action:focus-visible, .recent-row:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
.profile-alert { display: flex; align-items: center; gap: 8px; margin-bottom: 16px; padding: 10px 12px; border: 1px solid color-mix(in oklch, var(--danger) 25%, var(--border)); background: var(--danger-soft); color: var(--danger); font-size: 12px; }
.profile-alert span:nth-child(2) { flex: 1; }
.profile-alert button, .text-action { border: 0; background: transparent; color: inherit; cursor: pointer; text-decoration: underline; font: inherit; }
.alert-icon { display: grid; place-items: center; width: 18px; height: 18px; border-radius: 50%; background: var(--danger); color: #fff; font-weight: 700; }
.student-identity, .dashboard-panel, .security-bar { border: 1px solid var(--border); border-radius: 10px; background: var(--surface); }
.student-identity { display: flex; align-items: center; justify-content: space-between; gap: 20px; padding: 22px 24px; margin-bottom: 12px; }
.identity-main { display: flex; align-items: center; gap: 16px; min-width: 0; }
.identity-avatar { display: grid; place-items: center; width: 64px; height: 64px; flex: 0 0 64px; border-radius: 16px; background: var(--accent); color: #fff; font: 700 25px/1 var(--font-display); }
.identity-copy { min-width: 0; }
.identity-name-row { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.identity-name-row h2 { font: 700 21px/1.2 var(--font-display); }
.status-pill { display: inline-flex; align-items: center; gap: 5px; padding: 4px 8px; border-radius: 999px; font-size: 10px; }
.status-pill.online { background: var(--success-soft); color: var(--success); }
.status-pill.offline { background: var(--danger-soft); color: var(--danger); }
.status-pill i { display: inline-block; width: 6px; height: 6px; border-radius: 50%; background: currentColor; }
.identity-role { margin-top: 6px; font-size: 14px; }
.identity-caption { margin-top: 3px; color: var(--muted); font-size: 11px; }
.identity-actions { display: flex; align-items: center; gap: 8px; flex-shrink: 0; }
.primary-action { display: inline-flex; align-items: center; justify-content: center; border-radius: 7px; background: var(--accent); color: #fff; padding: 9px 13px; font-size: 12px; text-decoration: none; }
.primary-action:hover { background: var(--accent-hover); color: #fff; text-decoration: none; }
.student-metrics { display: grid; grid-template-columns: repeat(4, 1fr); gap: 1px; margin-bottom: 20px; border: 1px solid var(--border); border-radius: 10px; overflow: hidden; background: var(--border); }
.metric-cell { display: grid; gap: 5px; padding: 14px 17px; background: var(--surface); }
.metric-cell span, .metric-cell small, .panel-heading > span { color: var(--muted); font-size: 11px; }
.metric-cell strong { font: 700 25px/1 var(--font-mono); }
.student-dashboard-grid { display: grid; grid-template-columns: 1.15fr .85fr; gap: 16px; }
.dashboard-panel { overflow: hidden; }
.panel-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding: 16px 18px 12px; border-bottom: 1px solid var(--border); }
.panel-heading h2 { margin-top: 6px; font: 700 15px/1.2 var(--font-display); }
.panel-state { color: var(--danger) !important; }
.panel-link { color: var(--accent); font-size: 11px; text-decoration: none; }
.panel-link:hover { text-decoration: underline; }
.continue-content { display: flex; align-items: center; gap: 12px; padding: 20px 18px; min-height: 126px; }
.continue-icon { display: grid; place-items: center; width: 42px; height: 42px; flex: 0 0 42px; border-radius: 10px; background: var(--accent-soft); color: var(--accent); }
.continue-icon svg { width: 22px; height: 22px; }
.continue-copy { min-width: 0; flex: 1; }
.case-status { color: var(--accent); font-size: 10px; font-weight: 600; }
.continue-copy h3 { margin-top: 4px; overflow: hidden; font-size: 14px; text-overflow: ellipsis; white-space: nowrap; }
.continue-copy p { margin-top: 5px; color: var(--muted); font-size: 11px; }
.panel-action { display: inline-flex; align-items: center; gap: 6px; flex-shrink: 0; border-radius: 7px; background: var(--accent); color: #fff; padding: 8px 10px; font-size: 11px; text-decoration: none; }
.panel-action:hover { color: #fff; text-decoration: none; }
.panel-empty { display: grid; align-content: center; gap: 6px; min-height: 126px; padding: 20px 18px; }
.panel-empty strong { font-size: 13px; }
.panel-empty p { color: var(--muted); font-size: 11px; line-height: 1.5; }
.panel-empty .text-action { justify-self: start; margin-top: 3px; color: var(--accent); text-decoration: none; }
.panel-empty.compact { min-height: 110px; }
.recent-list { padding: 4px 18px 8px; }
.recent-row { display: flex; align-items: center; gap: 12px; padding: 11px 0; border-bottom: 1px solid var(--border); color: var(--fg); text-decoration: none; }
.recent-row:last-child { border-bottom: 0; }
.recent-row:hover { color: var(--accent); text-decoration: none; }
.recent-main { display: grid; min-width: 0; flex: 1; gap: 4px; }
.recent-main strong { overflow: hidden; font-size: 12px; text-overflow: ellipsis; white-space: nowrap; }
.recent-main small { color: var(--muted); font-size: 10px; }
.recent-score { display: grid; justify-items: end; flex-shrink: 0; color: var(--accent); font: 600 13px/1 var(--font-mono); }
.recent-score small { margin-top: 4px; color: var(--muted); font: 400 10px/1 var(--font-body); }
.links-panel { grid-column: span 2; }
.link-list { display: grid; grid-template-columns: repeat(3, 1fr); gap: 0 18px; padding: 4px 18px 10px; }
.workspace-link { display: flex; align-items: center; gap: 9px; padding: 12px 0; border-bottom: 1px solid var(--border); color: var(--fg); text-decoration: none; }
.workspace-link:hover { color: var(--accent); text-decoration: none; }
.link-icon { display: grid; place-items: center; width: 28px; height: 28px; flex: 0 0 28px; border-radius: 7px; background: var(--accent-soft); color: var(--accent); font-size: 16px; }
.workspace-link > span:nth-child(2) { display: grid; min-width: 0; flex: 1; }
.workspace-link strong { font-size: 12px; }
.workspace-link small { margin-top: 2px; overflow: hidden; color: var(--muted); font-size: 10px; text-overflow: ellipsis; white-space: nowrap; }
.workspace-link b { color: var(--muted); font-size: 16px; }
.mono { font-family: var(--font-mono); }
.student-loading { display: grid; grid-template-columns: repeat(4, 1fr); gap: 1px; margin-bottom: 20px; border: 1px solid var(--border); border-radius: 10px; overflow: hidden; background: var(--border); }
.loading-block, .loading-wide { min-height: 92px; background: linear-gradient(90deg, var(--surface) 25%, var(--accent-light) 50%, var(--surface) 75%); background-size: 200% 100%; animation: student-shimmer 1.5s ease-in-out infinite; }
.loading-wide { grid-column: 1 / -1; min-height: 220px; }
@keyframes student-shimmer { from { background-position: 200% 0; } to { background-position: -200% 0; } }
.security-bar { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin-top: 16px; padding: 13px 18px; }
.security-bar > div { display: flex; align-items: center; gap: 10px; }
.security-icon { display: grid; place-items: center; width: 24px; height: 24px; border-radius: 50%; background: var(--success-soft); color: var(--success); font-size: 12px; }
.security-bar strong { font-size: 12px; }
.security-bar p { margin-top: 2px; color: var(--muted); font-size: 10px; }
.logout-button { color: var(--danger); }
@media (prefers-reduced-motion: reduce) { .loading-block, .loading-wide { animation: none; } }
@media (max-width: 800px) {
  .student-profile-header, .student-identity, .security-bar { align-items: flex-start; flex-direction: column; }
  .identity-actions { width: 100%; }
  .primary-action, .secondary-action { flex: 1; }
  .student-metrics { grid-template-columns: repeat(2, 1fr); }
  .student-dashboard-grid { grid-template-columns: 1fr; }
  .links-panel { grid-column: span 1; }
  .link-list { grid-template-columns: 1fr; }
  .student-loading { grid-template-columns: repeat(2, 1fr); }
}
@media (max-width: 480px) {
  .student-profile-header h1 { font-size: 21px; }
  .student-identity { padding: 18px; }
  .metric-cell { padding: 12px; }
  .metric-cell strong { font-size: 21px; }
  .continue-content { align-items: flex-start; flex-wrap: wrap; }
  .panel-action { margin-left: 54px; }
}
</style>
