<template>
  <!-- 学生端只有实训一个入口，不用侧栏，改为顶部导航 -->
  <div v-if="isStudent" class="student-shell">
    <header class="student-topbar">
      <router-link to="/training" class="student-brand" aria-label="云脑实训 首页">
        <span class="sidebar-logo">+</span>
        <span class="student-brand-text">云脑实训</span>
      </router-link>
      <nav class="student-nav" aria-label="实训导航">
        <router-link v-for="t in STUDENT_NAV" :key="t.id" :to="t.to" class="student-nav-link"
          :class="{ on: studentActive === t.id }" :aria-current="studentActive === t.id ? 'page' : undefined">{{ t.label }}</router-link>
      </nav>
      <div class="header-spacer"></div>
      <router-link to="/profile" class="student-user" :class="{ on: route.path === '/profile' }" title="个人中心">
        <span class="doctor-avatar">{{ doctorAvatar }}</span>
        <span class="student-user-text">
          <span class="doctor-name">{{ doctorName }}</span>
          <span class="doctor-role">个人中心</span>
        </span>
      </router-link>
    </header>
    <main class="student-main">
      <slot />
    </main>
    <Teleport to="body">
      <div class="toast" :class="[toastType, toastVisible ? 'show' : '']">{{ toastMsg }}</div>
    </Teleport>
  </div>

  <div v-else class="app-shell" @keydown.esc="mobileNavOpen = false">
    <button
      v-if="mobileNavOpen"
      class="mobile-nav-backdrop"
      type="button"
      aria-label="关闭导航菜单"
      @click="mobileNavOpen = false"
    ></button>
    <nav id="doctor-navigation" class="sidebar" :class="{ collapsed: sidebarCollapsed, 'mobile-open': mobileNavOpen }">
      <div class="sidebar-header">
        <div class="sidebar-logo">+</div>
        <h1>云脑诊疗</h1>
      </div>
      <div class="sidebar-nav">
        <div class="nav-label">{{ navLabel }}</div>
        <router-link
          v-for="item in navItems"
          :key="item.id"
          :to="item.to"
          class="nav-item"
          :class="{ active: isNavItemActive(item), 'pharmacy-nav-item': currentRole === 'pharmacy' }"
          @click="onNavClick"
        >
          <svg v-html="item.icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" />
          <span class="nav-text">{{ item.label }}</span>
          <span v-if="item.badge" class="badge-count">{{ item.badge }}</span>
        </router-link>
        <router-link to="/profile" class="nav-item nav-bottom" @click="onNavClick">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="10" cy="8" r="3"/><path d="M3 17c1-3 4-5 7-5s6 2 7 5"/></svg>
          <span class="nav-text">个人中心</span>
        </router-link>
      </div>
    </nav>

    <div class="main-area">
      <header class="top-header">
        <button
          class="mobile-nav-toggle"
          type="button"
          :aria-expanded="mobileNavOpen"
          aria-controls="doctor-navigation"
          :aria-label="mobileNavOpen ? '关闭导航菜单' : '打开导航菜单'"
          @click="mobileNavOpen = !mobileNavOpen"
        >
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.7" aria-hidden="true">
            <path d="M3 5h14M3 10h14M3 15h14" />
          </svg>
        </button>
        <span class="page-title">{{ title }}</span>
        <span class="breadcrumb" v-if="breadcrumb.length">
          <template v-for="(cr, i) in breadcrumb" :key="i">
            <router-link :to="cr.to">{{ cr.label }}</router-link>
            <span v-if="i < breadcrumb.length - 1">/</span>
          </template>
        </span>
        <div class="header-spacer"></div>
        <div class="header-actions">
          <div class="note-wrap">
          <button class="icon-btn" type="button" :aria-expanded="noteOpen" aria-controls="doctor-notes" @click="toggleNotes" title="通知">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="18" height="18"><path d="M10 2a6 6 0 0 0-6 6v3l-1 2h14l-1-2V8a6 6 0 0 0-6-6zM8 16a2 2 0 1 0 4 0"/></svg>
            <span v-if="unreadCount > 0" class="dot"></span>
          </button>
          <div v-if="noteOpen" id="doctor-notes" class="note-panel" role="region" aria-label="通知">
            <p v-if="!notes.length" class="note-empty">暂无通知</p>
            <button v-for="note in notes.slice(0, 8)" :key="note.id" type="button" class="note-item" :class="{ unread: isUnread(note) }" @click="openNote(note)">
              <strong>{{ note.title }}</strong>
              <span>{{ noteText(note) }}</span>
            </button>
          </div>
          </div>
          <div class="doctor-info">
            <div class="doctor-avatar">{{ doctorAvatar }}</div>
            <div class="doctor-meta">
              <div class="doctor-name">{{ doctorName }}</div>
              <div class="doctor-role">{{ doctorTitle }}</div>
            </div>
          </div>
        </div>
      </header>
      <div class="main-content">
        <slot />
      </div>
    </div>

    <Teleport to="body">
      <div class="toast" :class="[toastType, toastVisible ? 'show' : '']" id="toast">{{ toastMsg }}</div>
    </Teleport>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRole } from '@/composables/useRole'
import { DOCTOR_INFO_EVENT, getDoctorInfo, fetchNotifications, markNotificationRead } from '@/api/client'
import type { NotificationItem } from '@/types'

const route = useRoute()
const router = useRouter()
const sidebarCollapsed = ref(false)
const mobileNavOpen = ref(false)
const toastVisible = ref(false)
const toastMsg = ref('')
const toastType = ref('info')
const unreadCount = ref(0)
const noteOpen = ref(false)
const notes = ref<NotificationItem[]>([])
const shellDocumentClass = 'doctor-shell-page'

const title = computed(() => route.meta?.title || '')
const breadcrumb = computed<Array<{ to: string; label: string }>>(() => (route.meta?.breadcrumb as any) || [])

const { currentRole } = useRole()
const doctorInfo = ref(getDoctorInfo())
const reloadDoctorInfo = () => { doctorInfo.value = getDoctorInfo() }
window.addEventListener(DOCTOR_INFO_EVENT, reloadDoctorInfo)
onMounted(() => {
  document.documentElement.classList.add(shellDocumentClass)
  document.body.classList.add(shellDocumentClass)
  void loadNotes()
})
onBeforeUnmount(() => {
  window.removeEventListener(DOCTOR_INFO_EVENT, reloadDoctorInfo)
  document.documentElement.classList.remove(shellDocumentClass)
  document.body.classList.remove(shellDocumentClass)
})

const doctorName = computed(() => doctorInfo.value?.name || '张明远')
const doctorTitle = computed(() => {
  const info = doctorInfo.value
  if (!info) return '主任医师 · 神经内科'
  return [info.title, info.departmentName].filter(Boolean).join(' · ')
})

const isStudent = computed(() => currentRole.value === 'student')
// 三个入口都落在 /training，按 tab 区分；router-link-active 不看 query，所以自己判断选中项
const STUDENT_NAV = [
  { id: 'cases', label: '实训案例', to: '/training' },
  { id: 'board', label: '排行榜', to: { path: '/training', query: { tab: 'board' } } },
  { id: 'report', label: '学习报告', to: { path: '/training', query: { tab: 'report' } } },
]
const studentActive = computed(() => {
  if (!route.path.startsWith('/training')) return ''
  const tab = route.path === '/training' ? String(route.query?.tab ?? '') : ''
  return tab === 'board' || tab === 'report' ? tab : 'cases'
})
const doctorAvatar = computed(() => doctorName.value[0] || '张')

// SVG icon path generators (kept as inline strings since they're tiny)
const ICONS = {
  dashboard: '<rect x="3" y="3" width="6.5" height="6.5" rx="1"/><rect x="10.5" y="3" width="6.5" height="6.5" rx="1"/><rect x="3" y="10.5" width="6.5" height="6.5" rx="1"/><rect x="10.5" y="10.5" width="6.5" height="6.5" rx="1"/>',
  queue: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M3 8h14"/><path d="M8 3v14"/>',
  records: '<path d="M5 3h10a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z"/><path d="M8 7h4M8 11h4M8 15h2"/>',
  prescription: '<rect x="5" y="2" width="10" height="16" rx="2"/><path d="M9 8l2 2 2-2M10 10v4"/>',
  orders: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M7 7l6 6M13 7l-6 6"/>',
  manage: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M10 7v6M7 10h6"/>',
  entry: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M7 10l2 2 4-4"/>',
  dispense: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M7 7l2 2 4-4M7 13l2-2 4 4"/>',
  return: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M13 7l-2 2-4-4M13 13l-2-2-4 4"/>',
  inventory: '<rect x="3" y="3" width="14" height="14" rx="2"/><rect x="6" y="7" width="2" height="6" rx="0.5"/><rect x="9" y="5" width="2" height="8" rx="0.5"/><rect x="12" y="9" width="2" height="4" rx="0.5"/>',
  transactions: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M3 7h14M7 3v14"/>',
  archive: '<rect x="3" y="4" width="14" height="12" rx="2"/><path d="M3 8h14"/><path d="M8 12h4"/>',
}

// 按角色定义侧边栏导航
const ROLE_NAV = {
  doctor: {
    label: '门诊工作',
    items: [
      { id: 'workbench', label: '今日接诊', to: '/workbench', badge: 0, icon: ICONS.dashboard },
      { id: 'patient-list', label: '候诊', to: '/patient-list', badge: 0, icon: ICONS.queue },
      { id: 'medical-records', label: '病历', to: '/medical-records', badge: 0, icon: ICONS.records },
      { id: 'orders', label: '检查 / 检验', to: '/orders', badge: 0, icon: ICONS.orders },
      { id: 'critical-values', label: '危急值', to: '/critical-values', badge: 0, icon: ICONS.entry },
      { id: 'prescription', label: '处方', to: '/prescription', badge: 0, icon: ICONS.prescription },
      { id: 'training-manage', label: '实训管理', to: '/training-manage', badge: 0, icon: ICONS.manage },
    ],
  },
  exam: {
    label: '检查工作',
    items: [
      { id: 'exam-workbench', label: '检查工作台', to: '/exam-workbench', badge: 0, icon: ICONS.orders },
      { id: 'patient-archive', label: '患者档案', to: '/patient-archive', badge: 0, icon: ICONS.archive },
      { id: 'training-manage', label: '实训管理', to: '/training-manage', badge: 0, icon: ICONS.manage },
    ],
  },
  student: {
    label: '实训',
    items: [
      { id: 'training', label: '实训案例', to: '/training', badge: 0, icon: ICONS.records },
    ],
  },
  lab: {
    label: '检验工作',
    items: [
      { id: 'lab-workbench', label: '检验工作台', to: '/lab-workbench', badge: 0, icon: ICONS.orders },
      { id: 'lab-patient-archive', label: '患者检验档案', to: '/lab-patient-archive', badge: 0, icon: ICONS.archive },
      { id: 'training-manage', label: '实训管理', to: '/training-manage', badge: 0, icon: ICONS.manage },
    ],
  },
  pharmacy: {
    label: '药房工作',
    items: [
      { id: 'pharmacy-workbench', label: '药房工作台', to: '/pharmacy-workbench', badge: 0, icon: ICONS.dispense },
      { id: 'pharmacy-inventory', label: '库存与批次', to: '/pharmacy-workbench?view=inventory', badge: 0, icon: ICONS.inventory },
      { id: 'pharmacy-transactions', label: '交易记录', to: '/pharmacy-workbench?view=transactions', badge: 0, icon: ICONS.transactions },
    ],
  },
}

const navLabel = computed(() => ROLE_NAV[currentRole.value]?.label || '门诊工作')
const navItems = computed(() => ROLE_NAV[currentRole.value]?.items || ROLE_NAV.doctor.items)

/**
 * Pharmacy navigation uses one route with a query parameter for three views.
 * Vue Router's inclusive active class ignores query values, so it marks all
 * three links as active. Keep the active state tied to the actual view.
 */
function isNavItemActive(item: { id: string }): boolean {
  if (currentRole.value !== 'pharmacy' || route.path !== '/pharmacy-workbench') return false
  const view = typeof route.query.view === 'string' ? route.query.view : 'queue'
  if (item.id === 'pharmacy-workbench') return view !== 'inventory' && view !== 'transactions'
  if (item.id === 'pharmacy-inventory') return view === 'inventory'
  if (item.id === 'pharmacy-transactions') return view === 'transactions'
  return false
}

function toggleSidebar() { sidebarCollapsed.value = !sidebarCollapsed.value }

function onNavClick() {
  if (window.innerWidth < 1024) sidebarCollapsed.value = true
  if (window.innerWidth < 769) mobileNavOpen.value = false
}

function isUnread(note: NotificationItem) {
  return note.read === false || (note.read == null && !(note as NotificationItem & { readAt?: string | null }).readAt)
}
function noteText(note: NotificationItem) {
  return note.content.replace(/reviewCase=\d+\s*/g, '').trim()
}
async function loadNotes() {
  try {
    const res = await fetchNotifications() as NotificationListShape
    const list = res.messages || res.items || []
    notes.value = list
    unreadCount.value = typeof res.unreadCount === 'number' ? res.unreadCount : list.filter(isUnread).length
  } catch { /* the bell stays quiet when notifications are unavailable */ }
}
async function toggleNotes() {
  noteOpen.value = !noteOpen.value
  if (noteOpen.value) await loadNotes()
}
async function openNote(note: NotificationItem) {
  noteOpen.value = false
  if (isUnread(note)) {
    try { await markNotificationRead(note.id) } catch { /* opening the case still matters */ }
    note.read = true
    unreadCount.value = Math.max(0, unreadCount.value - 1)
  }
  const match = note.content.match(/reviewCase=(\d+)/)
  if (!match) return
  const caseId = Number(match[1])
  await router.push({ path: '/training-manage', query: { reviewCase: String(caseId) } })
  window.dispatchEvent(new CustomEvent('training-review-focus', { detail: { caseId } }))
}
type NotificationListShape = { unreadCount?: number; messages?: NotificationItem[]; items?: NotificationItem[] }

function showToast(msg: string, type: string = 'info') {
  toastMsg.value = msg
  toastType.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}

defineExpose({ showToast })
</script>

<style scoped>
.mobile-nav-toggle,
.mobile-nav-backdrop { display: none; }
.note-wrap { position: relative; }
.note-panel { position: absolute; top: calc(100% + 8px); right: 0; z-index: 30; width: min(360px, 80vw); max-height: 360px; overflow: auto; padding: 8px; border: 1px solid var(--border); border-radius: 10px; background: var(--surface); box-shadow: 0 8px 24px rgba(0, 0, 0, 0.12); }
.note-item, .note-empty { display: block; width: 100%; margin: 0; padding: 8px 10px; border: 0; border-radius: 8px; background: transparent; text-align: left; }
.note-item { cursor: pointer; }
.note-item strong, .note-item span { display: block; }
.note-item span { margin-top: 2px; color: var(--muted); font-size: 12px; line-height: 1.4; }
.note-item.unread strong { color: var(--accent); }
.note-empty { color: var(--muted); font-size: 13px; }

/* 个人中心固定在侧边栏底部 */
.nav-bottom { margin-top: auto; }

/* All pharmacy links resolve to the same path and differ by ?view=. Reset
   Vue Router's path-only active class for the two links that are not selected. */
.nav-item.pharmacy-nav-item.router-link-active:not(.active) {
  background: transparent;
  color: var(--sidebar-fg);
  font-weight: 500;
}
.nav-item.pharmacy-nav-item.router-link-active:not(.active)::before { display: none; }
.nav-item.pharmacy-nav-item.router-link-active:not(.active) svg { opacity: 0.75; }

/* ═══ 学生端：顶部导航 ═══ */
.student-shell { display: flex; flex-direction: column; height: 100vh; min-height: 0; overflow: hidden; background: var(--bg); }
.student-topbar {
  height: var(--topnav-h); flex-shrink: 0;
  display: flex; align-items: center; gap: 28px;
  padding: 0 28px;
  background: var(--surface); border-bottom: 1px solid var(--border);
}
.student-brand { display: flex; align-items: center; gap: 10px; color: var(--fg); text-decoration: none; }
.student-brand:hover { text-decoration: none; }
.student-brand-text { font: 600 16px/1 var(--font-display); white-space: nowrap; }
.student-nav { display: flex; align-items: stretch; gap: 4px; height: 100%; }
.student-nav-link {
  position: relative; display: flex; align-items: center;
  padding: 0 14px; color: var(--muted);
  font: 500 14px/1 var(--font-body); white-space: nowrap; text-decoration: none;
  transition: color 0.15s;
}
.student-nav-link:hover { color: var(--fg); text-decoration: none; }
.student-nav-link.on { color: var(--accent); font-weight: 600; }
.student-nav-link.on::after {
  content: ''; position: absolute; left: 14px; right: 14px; bottom: 0;
  height: 3px; border-radius: 3px 3px 0 0; background: var(--accent);
}
.student-user {
  display: flex; align-items: center; gap: 8px;
  padding: 4px 10px 4px 4px; border-radius: 999px;
  color: var(--fg); text-decoration: none; transition: background 0.15s;
}
.student-user:hover, .student-user.on { background: var(--accent-soft); text-decoration: none; }
.student-user-text { display: flex; flex-direction: column; gap: 3px; line-height: 1; }
.student-brand:focus-visible, .student-nav-link:focus-visible, .student-user:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
.student-main { flex: 1; min-height: 0; overflow-y: auto; padding: 24px 28px 32px; overscroll-behavior: contain; }

@media (max-width: 640px) {
  .student-topbar { gap: 8px; padding: 0 12px; }
  .student-brand-text, .student-user-text { display: none; }
  .student-nav-link { padding: 0 9px; font-size: 13px; }
  .student-nav-link.on::after { left: 9px; right: 9px; }
  .student-user { padding: 2px; }
  .student-main { padding: 14px 12px 24px; }
}

/* 手机上把桌面侧栏改为按需打开的抽屉，释放工作区宽度。 */
@media (max-width: 768px) {
  .mobile-nav-toggle {
    display: grid;
    place-items: center;
    width: 34px;
    height: 34px;
    flex: 0 0 auto;
    border: 1px solid var(--border);
    border-radius: 8px;
    color: var(--fg);
    background: var(--surface);
  }
  .mobile-nav-toggle svg { width: 18px; height: 18px; }
  .mobile-nav-toggle:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
  .mobile-nav-backdrop {
    display: block;
    position: fixed;
    inset: 0;
    z-index: 90;
    border: 0;
    background: rgba(14, 31, 24, 0.28);
  }
  .sidebar {
    position: fixed;
    inset: 0 auto 0 0;
    width: min(82vw, 248px);
    transform: translateX(-102%);
    transition: transform 0.2s var(--ease-out), box-shadow 0.2s var(--ease-out);
    box-shadow: 6px 0 24px rgba(0, 0, 0, 0.12);
    z-index: 100;
  }
  .sidebar.mobile-open { transform: translateX(0); }
  .sidebar .sidebar-header h1,
  .sidebar .nav-text,
  .sidebar .nav-label,
  .sidebar .badge-count { display: revert; }
  .sidebar .nav-item,
  .sidebar.expanded .nav-item { justify-content: flex-start; padding: 10px 12px; }
  .sidebar .sidebar-header { height: 60px; }
  .sidebar .nav-item svg { width: 18px; height: 18px; }
  .top-header { gap: 10px; padding: 0 12px; }
  .top-header .breadcrumb { display: none; }
  .top-header .page-title { font-size: 14px; }
  .doctor-info { padding-left: 8px; }
  .doctor-meta { display: none; }
  .header-actions { margin-left: auto; }
  .main-content { padding: 10px 12px 18px; }
}
</style>
