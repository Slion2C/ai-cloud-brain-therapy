<template>
  <div>
    <div v-if="errorMsg" class="alert alert-danger mb-md" role="alert">
      <span>!</span><span>{{ errorMsg }}</span>
    </div>

    <div v-if="loading" class="section-card loading-card">
      <span class="spinner spinner-sm" aria-hidden="true"></span>
      <span>正在加载工作台数据...</span>
    </div>

    <template v-else>
      <div class="stat-grid" role="group" aria-label="今日概览">
        <div v-for="(stat, index) in stats" :key="stat.label" class="stat-card fade-in" :style="{ animationDelay: index * 0.06 + 's' }">
          <div class="stat-icon" :class="stat.color" aria-hidden="true" v-html="stat.icon"></div>
          <div class="stat-number" role="status">{{ stat.value }}</div>
          <div class="stat-label">{{ stat.label }}</div>
          <div class="stat-trend" :class="stat.trendClass || ''">{{ stat.trend }}</div>
        </div>
      </div>

      <div class="grid-2-1">
        <div class="left-col-stack">
          <section class="section-card">
            <div class="section-title">{{ primaryListTitle }}</div>
            <div class="section-body card-list-body">
              <EmptyState v-if="!workbench.recentPatients.length" text="暂无待处理任务" />
              <div v-for="(item, index) in workbench.recentPatients" :key="`${item.title}-${index}`" class="list-row" :class="{ 'no-border': index === workbench.recentPatients.length - 1 }">
                <div class="list-row-avatar">{{ item.title.slice(0, 1) }}</div>
                <div class="list-row-info">
                  <div class="list-row-title">
                    {{ item.title }}
                    <span v-if="item.status" :class="['badge', badgeClass(item.level)]">{{ item.status }}</span>
                  </div>
                  <div class="list-row-detail">{{ item.description }}</div>
                </div>
                <router-link v-if="item.targetPath" :to="item.targetPath" class="btn btn-sm btn-secondary">{{ item.actionText || '查看' }}</router-link>
              </div>
            </div>
          </section>

          <section class="section-card">
            <div class="section-title">{{ secondaryListTitle }}</div>
            <div class="section-body">
              <EmptyState v-if="!workbench.pendingPrescriptionReviews.length" text="暂无待处理事项" />
              <div v-for="(item, index) in workbench.pendingPrescriptionReviews" :key="`${item.title}-${index}`" class="rx-item">
                <div class="rx-item-info">
                  <div class="rx-item-name">{{ item.title }}</div>
                  <div class="rx-item-meta">{{ item.description }}</div>
                </div>
                <span v-if="item.status" class="badge" :class="badgeClass(item.level)">{{ item.status }}</span>
              </div>
            </div>
          </section>
        </div>

        <div class="right-col-stack">
          <section class="section-card">
            <div class="section-title">系统通知</div>
            <div class="section-body card-list-body">
              <EmptyState v-if="!workbench.notices.length" text="暂无通知" />
              <div v-for="(notice, index) in workbench.notices" :key="`${notice.title}-${index}`" class="notice-row" :class="{ 'no-border': index === workbench.notices.length - 1 }">
                <span class="notice-dot" :class="notice.level === 'danger' ? 'unread' : 'read'" aria-hidden="true"></span>
                <div class="notice-content">
                  <div class="notice-text">{{ notice.title }}</div>
                  <div class="notice-time">{{ notice.description }}</div>
                </div>
              </div>
            </div>
          </section>

          <section class="section-card">
            <div class="section-title">快捷操作</div>
            <div class="section-body quick-actions">
              <EmptyState v-if="!workbench.quickActions.length" text="暂无快捷操作" />
              <router-link
                v-for="(action, index) in workbench.quickActions"
                :key="`${action.title}-${index}`"
                :to="action.targetPath || '/dashboard'"
                class="btn btn-secondary action-btn"
              >
                {{ action.title }}
              </router-link>
            </div>
          </section>
        </div>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">// @ts-nocheck
import { computed, defineComponent, h, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useDoctorConsultation } from '@/composables/useDoctorConsultation'
const { fetchDoctorWorkbench, clearDoctorSession } = useDoctorConsultation()
import { useRole } from '@/composables/useRole'

const router = useRouter()
const { currentRole } = useRole()
const loading = ref(false)
const errorMsg = ref('')
const workbench = reactive({
  statistics: {
    pendingCount: 0,
    completedCount: 0,
    highRiskCount: 0,
    pendingPrescriptionReviewCount: 0,
  },
  recentPatients: [],
  pendingPrescriptionReviews: [],
  notices: [],
  quickActions: [],
})

const roleText = computed(() => {
  const map = {
    doctor: '门诊',
    exam: '检查',
    lab: '检验',
    pharmacy: '药房',
  }
  return map[currentRole.value] || '门诊'
})

const primaryListTitle = computed(() => {
  if (currentRole.value === 'doctor') return '最近患者'
  return `${roleText.value}待处理任务`
})

const secondaryListTitle = computed(() => {
  if (currentRole.value === 'pharmacy') return '待发药处方'
  if (currentRole.value === 'doctor') return '待处理处方审核'
  return '补充待办'
})

const stats = computed(() => [
  {
    value: String(workbench.statistics.pendingCount ?? 0),
    label: `${roleText.value}待处理`,
    trend: '来自后端工作台',
    color: 'accent',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="3" y="2" width="14" height="16" rx="2"/><path d="M7 7h6"/><path d="M7 11h6"/><path d="M7 15h3"/></svg>',
  },
  {
    value: String(workbench.statistics.completedCount ?? 0),
    label: '今日已完成',
    trend: '持续更新',
    color: 'success',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><path d="M4 10l4 4 8-8"/></svg>',
  },
  {
    value: String(workbench.statistics.highRiskCount ?? 0),
    label: '高风险提醒',
    trend: '需优先关注',
    trendClass: 'down',
    color: 'danger',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><path d="M10 2L2 18h16L10 2z"/><path d="M10 8v4"/><path d="M10 14v.5"/></svg>',
  },
  {
    value: String(workbench.statistics.pendingPrescriptionReviewCount ?? 0),
    label: currentRole.value === 'pharmacy' ? '待发药处方' : '待审核处方',
    trend: currentRole.value === 'doctor' ? '等待 AI 审核确认' : '按角色展示',
    color: 'warning',
    icon: '<svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" width="18" height="18"><rect x="5" y="2" width="10" height="16" rx="2"/><path d="M5 8h10"/></svg>',
  },
])

const EmptyState = defineComponent({
  props: { text: { type: String, required: true } },
  setup(props) {
    return () => h('div', { class: 'empty-state' }, props.text)
  },
})

function badgeClass(level) {
  if (level === 'danger') return 'badge-danger'
  if (level === 'warning') return 'badge-warning'
  if (level === 'normal') return 'badge-info'
  return 'badge-success'
}

async function loadWorkbench() {
  loading.value = true
  errorMsg.value = ''
  try {
    const data = await fetchDoctorWorkbench(currentRole.value)
    Object.assign(workbench, {
      statistics: data.statistics || workbench.statistics,
      recentPatients: data.recentPatients || [],
      pendingPrescriptionReviews: data.pendingPrescriptionReviews || [],
      notices: data.notices || [],
      quickActions: data.quickActions || [],
    })
  } catch (error) {
    errorMsg.value = error.message || '工作台加载失败'
    if (errorMsg.value.includes('Token')) {
      clearDoctorSession()
      router.push('/login')
    }
  } finally {
    loading.value = false
  }
}

onMounted(loadWorkbench)
watch(currentRole, loadWorkbench)
</script>

<style scoped>
.left-col-stack, .right-col-stack { display: flex; flex-direction: column; gap: 20px; }
.loading-card { display: flex; align-items: center; gap: 10px; padding: 18px 20px; }
.card-list-body { padding: 0 20px; }
.list-row { display: flex; align-items: center; gap: 12px; padding: 10px 0; border-bottom: 1px solid var(--border); }
.list-row.no-border { border-bottom: 0; }
.list-row-avatar { width: 34px; height: 34px; border-radius: 50%; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font: 600 13px/1 var(--font-display); flex-shrink: 0; }
.list-row-info { flex: 1; min-width: 0; }
.list-row-title { font: 500 13px/1 var(--font-body); display: flex; align-items: center; gap: 6px; }
.list-row-detail { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 2px; }
.rx-item { display: flex; align-items: center; justify-content: space-between; padding: 10px 14px; background: var(--accent-bg); border-radius: 8px; margin-bottom: 6px; }
.rx-item:last-child { margin-bottom: 0; }
.rx-item-info { flex: 1; min-width: 0; }
.rx-item-name { font: 500 13px/1 var(--font-body); }
.rx-item-meta { font: 400 12px/1 var(--font-body); color: var(--muted); margin-top: 2px; }
.notice-row { display: flex; align-items: flex-start; gap: 10px; padding: 10px 0; border-bottom: 1px solid var(--border); }
.notice-row.no-border { border-bottom: 0; }
.notice-dot { width: 6px; height: 6px; border-radius: 50%; margin-top: 6px; flex-shrink: 0; }
.notice-dot.unread { background: var(--accent); }
.notice-dot.read { background: var(--border); }
.notice-content { flex: 1; }
.notice-text { font: 500 13px/1.4 var(--font-body); }
.notice-time { font: 400 11px/1.4 var(--font-body); color: var(--muted); margin-top: 3px; }
.quick-actions { display: flex; flex-direction: column; gap: 8px; }
.action-btn { justify-content: center; width: 100%; }
.empty-state { padding: 18px; text-align: center; color: var(--muted); font: 400 13px/1.5 var(--font-body); }
</style>
