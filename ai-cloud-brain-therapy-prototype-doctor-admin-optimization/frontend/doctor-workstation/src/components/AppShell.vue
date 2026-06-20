<template>
  <div class="app-shell">
    <nav class="sidebar" :class="{ collapsed: sidebarCollapsed }">
      <div class="sidebar-header">
        <div class="sidebar-logo">+</div>
        <h1>浜戣剳璇婄枟</h1>
      </div>
      <div class="sidebar-nav">
        <div class="nav-label">{{ roleLabel }}</div>
        <router-link
          v-for="item in filteredNavItems"
          :key="item.id"
          :to="item.to"
          class="nav-item"
          @click="onNavClick"
        >
          <svg v-html="item.icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" />
          <span class="nav-text">{{ item.label }}</span>
          <span v-if="item.badge" class="badge-count">{{ item.badge }}</span>
        </router-link>
        <div v-if="currentRole === 'doctor' && currentPatient" class="patient-subnav">
          <div class="patient-subnav-label">{{ currentPatient.patientName || '褰撳墠鎮ｈ€? }}</div>
          <router-link
            v-for="item in patientSubnavItems"
            :key="item.id"
            :to="item.to"
            class="nav-item sub-nav-item"
            @click="onNavClick"
          >
            <span class="sub-dot"></span>
            <span class="nav-text">{{ item.label }}</span>
          </router-link>
        </div>
        <router-link to="/profile" class="nav-item nav-profile" @click="onNavClick">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5">
            <circle cx="10" cy="8" r="3" />
            <path d="M3 17c1-3 4-5 7-5s6 2 7 5" />
          </svg>
          <span class="nav-text">涓汉涓績</span>
        </router-link>
      </div>
    </nav>

    <div class="main-area">
      <header class="top-header">
        <button class="icon-btn mobile-toggle" @click="toggleSidebar" id="sidebar-toggle">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="18" height="18">
            <path d="M3 5h14M3 10h14M3 15h14" />
          </svg>
        </button>
        <span class="page-title">{{ title }}</span>
        <div class="header-spacer"></div>
        <div class="header-actions">
          <select class="role-select" :value="currentRole" @change="handleRoleChange">
            <option v-for="role in ROLES" :key="role.id" :value="role.id">{{ role.label }}</option>
          </select>
          <div class="notification-wrap">
            <button class="icon-btn" @click="toggleNotifications" title="通知">
              <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="18" height="18">
                <path d="M10 2a6 6 0 0 0-6 6v3l-1 2h14l-1-2V8a6 6 0 0 0-6-6zM8 16a2 2 0 1 0 4 0" />
              </svg>
              <span v-if="unreadCount > 0" class="notification-badge">{{ unreadCount > 99 ? '99+' : unreadCount }}</span>
            </button>
            <div v-if="notificationsOpen" class="notification-panel">
              <div class="notification-title">通知</div>
              <button
                v-for="message in notifications"
                :key="message.id"
                type="button"
                class="notification-item"
                :class="{ unread: message.status !== 'READ' }"
                @click="readNotification(message)"
              >
                <strong>{{ message.title }}</strong>
                <span>{{ message.content }}</span>
              </button>
              <div v-if="notifications.length === 0" class="notification-empty">暂无通知</div>
            </div>
          </div>
          <div class="doctor-info">
            <div class="doctor-avatar">{{ avatarText }}</div>
            <div class="doctor-meta">
              <div class="doctor-name">{{ doctorInfo?.name || '鍖荤敓' }}</div>
              <div class="doctor-role">{{ doctorSubTitle }}</div>
            </div>
          </div>
          <button class="btn btn-ghost btn-sm" type="button" @click="logout">閫€鍑?/button>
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

<script setup>
import { ref, computed, onBeforeUnmount, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRole } from '@/composables/useRole'
import { clearDoctorSession, fetchNotifications, getCurrentPatientContext, getDoctorInfo, getDoctorToken, markNotificationRead } from '@/api/client'
import { createNotificationSocket } from '@/api/notificationSocket'

const route = useRoute()
const router = useRouter()
const sidebarCollapsed = ref(false)
const toastVisible = ref(false)
const toastMsg = ref('')
const toastType = ref('info')
const doctorInfo = ref(getDoctorInfo())
const currentPatient = ref(getCurrentPatientContext())
const notifications = ref([])
const unreadCount = ref(0)
const notificationsOpen = ref(false)
let notificationSocket = null

const title = computed(() => route.meta?.title || '')
const { currentRole, ROLES, setRole, roleLabel } = useRole()

const roleNavMap = {
  doctor: ['dashboard', 'patient-list', 'exam-results', 'lab-results', 'outpatient-confirm', 'prescription'],
  exam: ['dashboard', 'exam-orders'],
  lab: ['dashboard', 'lab-orders'],
  pharmacy: ['dashboard', 'pharmacy-dispense', 'pharmacy-return', 'pharmacy-inventory', 'pharmacy-transactions'],
}

const navItems = [
  { id: 'dashboard', label: '宸ヤ綔鍙?, to: '/dashboard', badge: 0, icon: '<path d="M3 4h6v6H3zM11 4h6v4h-6zM11 10h6v6h-6zM3 12h6v4H3z"/>' },
  { id: 'patient-list', label: '鎮ｈ€呮煡鐪?, to: '/patient-list', badge: 8, icon: '<circle cx="10" cy="7" r="3.5"/><path d="M3 18c1.2-3 4-5 7-5s5.8 2 7 5"/>' },
  { id: 'medical-records', label: '鐥呭巻棣栭〉', to: '/medical-records', badge: 0, icon: '<path d="M5 3h10a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z"/><path d="M8 7h4M8 11h4M8 15h2"/>' },
  { id: 'exam-order', label: '寮€绔嬫鏌ョ敵璇?, to: '/orders/exam/create', badge: 0, icon: '<path d="M4 3h12v14H4z"/><circle cx="10" cy="10" r="2"/><path d="M10 8v4M8 10h4"/>' },
  { id: 'lab-order', label: '寮€绔嬫楠岀敵璇?, to: '/orders/lab/create', badge: 0, icon: '<rect x="4" y="3" width="12" height="14" rx="1"/><path d="M8 7v6M12 7v6M7 10h6"/>' },
  { id: 'consultation', label: '闂瘖璁板綍', to: '/consultation-record', badge: 0, icon: '<path d="M14 2H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2z"/><path d="M8 8h4M8 12h4"/>' },
  { id: 'exam-results', label: '妫€鏌ョ粨鏋?, to: '/results/exam', badge: 0, icon: '<circle cx="10" cy="10" r="7"/><path d="M10 7v4"/><path d="M10 14v.5"/>' },
  { id: 'lab-results', label: '妫€楠岀粨鏋?, to: '/results/lab', badge: 0, icon: '<path d="M6 3h8l2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5l2-2z"/><path d="M8 9h4M8 13h4"/>' },
  { id: 'outpatient-confirm', label: '闂ㄨ瘖纭', to: '/outpatient-confirm', badge: 0, icon: '<path d="M5 12l3 3 7-7"/><circle cx="10" cy="10" r="7"/>' },
  { id: 'prescription', label: '澶勬柟澶勭悊', to: '/prescription', badge: 0, icon: '<rect x="5" y="2" width="10" height="16" rx="2"/><path d="M9 8l2 2 2-2M10 10v4"/>' },
  { id: 'exam-orders', label: '妫€鏌ョ敵璇峰鐞?, to: '/exam-orders', badge: 0, icon: '<path d="M4 3h12v14H4z"/><circle cx="10" cy="10" r="2"/><path d="M10 8v4M8 10h4"/>' },
  { id: 'result-entry', label: '缁撴灉褰曞叆', to: '/result-entry', badge: 0, icon: '<path d="M5 3h10a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z"/><path d="M8 10l2 2 3-3M8 15l2 2 3-3"/>' },
  { id: 'lab-manage', label: '妫€鏌ョ鐞?, to: '/lab-manage', badge: 0, icon: '<rect x="4" y="3" width="12" height="14" rx="1"/><path d="M8 7v6M12 7v6M7 10h6"/>' },
  { id: 'lab-orders', label: '妫€楠岀敵璇峰鐞?, to: '/lab-orders', badge: 0, icon: '<rect x="4" y="3" width="12" height="14" rx="1"/><path d="M8 7v6M12 7v6M7 10h6"/>' },
  { id: 'lab-result-entry', label: '缁撴灉褰曞叆', to: '/lab-result-entry', badge: 0, icon: '<path d="M5 3h10a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z"/><path d="M8 10l2 2 3-3M8 15l2 2 3-3"/>' },
  { id: 'lab-test-manage', label: '妫€楠岀鐞?, to: '/lab-test-manage', badge: 0, icon: '<path d="M6 3h8l2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5l2-2z"/><path d="M8 9h4M8 13h4"/>' },
  { id: 'pharmacy-dispense', label: '鑽埧鍙戣嵂', to: '/pharmacy-dispense', badge: 0, icon: '<rect x="5" y="2" width="10" height="16" rx="2"/><path d="M5 8h10"/><path d="M10 12v4"/>' },
  { id: 'pharmacy-return', label: '鑽埧閫€鑽?, to: '/pharmacy-return', badge: 0, icon: '<path d="M4 10l3-3 3 3M7 7v8"/><rect x="3" y="4" width="14" height="14" rx="2"/>' },
  { id: 'pharmacy-inventory', label: '鑽簱绠＄悊', to: '/pharmacy-inventory', badge: 0, icon: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M3 9h14M9 3v14"/>' },
  { id: 'pharmacy-transactions', label: '浜ゆ槗璁板綍', to: '/pharmacy-transactions', badge: 0, icon: '<path d="M3 5h14M3 12h14M3 19h10"/><circle cx="17" cy="17" r="3"/><path d="M19 17h-4"/>' },
]

const filteredNavItems = computed(() => {
  const allowed = roleNavMap[currentRole.value] || roleNavMap.doctor
  return navItems.filter(item => allowed.includes(item.id))
})

const patientSubnavItems = computed(() => {
  if (!currentPatient.value) return []
  const { registrationId, patientId } = currentPatient.value
  return [
    { id: 'patient-detail', label: '鎮ｈ€呰鎯?, to: `/patient-detail?registrationId=${registrationId}` },
    { id: 'consultation', label: '闂瘖璁板綍', to: `/consultation-record?registrationId=${registrationId}&patientId=${patientId}` },
    { id: 'medical-records', label: '鐥呭巻棣栭〉', to: `/medical-records?registrationId=${registrationId}&patientId=${patientId}` },
  ]
})

const avatarText = computed(() => (doctorInfo.value?.name || '鍖?).slice(0, 1))
const doctorSubTitle = computed(() => {
  const title = doctorInfo.value?.title || roleLabel.value
  const department = doctorInfo.value?.departmentName || '鍖荤敓宸ヤ綔绔?
  return `${title} 路 ${department}`
})

function handleRoleChange(event) {
  setRole(event.target.value)
  if (router.currentRoute.value.path !== '/dashboard') {
    router.push('/dashboard')
  }
}

function toggleSidebar() {
  sidebarCollapsed.value = !sidebarCollapsed.value
}

function onNavClick() {
  if (window.innerWidth < 1024) sidebarCollapsed.value = true
}

function showToast(msg, type) {
  toastMsg.value = msg
  toastType.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}

function toggleNotifications() {
  notificationsOpen.value = !notificationsOpen.value
}

async function loadNotifications() {
  if (!getDoctorToken()) return
  try {
    const data = await fetchNotifications()
    notifications.value = data?.messages || []
    unreadCount.value = data?.unreadCount || 0
  } catch (error) {
    // 通知失败不影响医生主流程
  }
}

function handleNotificationEvent(event) {
  if (!event || event.type === 'CONNECTED' || event.type === 'PONG' || event.type === 'ACK') return
  if (typeof event.unreadCount === 'number') unreadCount.value = event.unreadCount
  if (event.type === 'READ') {
    notifications.value = notifications.value.map(item => item.id === event.id ? { ...item, status: 'READ', readAt: event.readAt } : item)
    return
  }
  if (event.type === 'NOTIFICATION') {
    notifications.value = [event, ...notifications.value.filter(item => item.id !== event.id)].slice(0, 50)
    showToast(event.title || '收到新通知', 'info')
  }
}

function connectNotifications() {
  if (!getDoctorToken()) return
  notificationSocket?.disconnect()
  notificationSocket = createNotificationSocket({
    getToken: getDoctorToken,
    onEvent: handleNotificationEvent,
    onError: () => {}
  })
  notificationSocket.connect()
}

async function readNotification(message) {
  if (!message?.id) return
  try {
    notificationSocket?.markRead(message.id)
    await markNotificationRead(message.id)
    await loadNotifications()
  } catch (error) {
    showToast(error.message || '通知已读失败', 'danger')
  }
}

function logout() {
  clearDoctorSession()
  router.push('/login')
}

function syncCurrentPatient(event) {
  currentPatient.value = event?.detail ?? getCurrentPatientContext()
}

onMounted(() => {
  window.addEventListener('doctor-current-patient-changed', syncCurrentPatient)
})

onBeforeUnmount(() => {
  window.removeEventListener('doctor-current-patient-changed', syncCurrentPatient)
})

defineExpose({ showToast })
</script>

<style scoped>
.role-select {
  padding: 5px 10px;
  border: 1px solid var(--border);
  border-radius: 6px;
  font: 500 12px/1 var(--font-body);
  background: var(--surface);
  color: var(--fg);
  cursor: pointer;
  outline: none;
}
.role-select:focus { border-color: var(--accent); }
.nav-profile { margin-top: auto; }
.patient-subnav { margin: -4px 0 6px 0; display: grid; gap: 4px; }
.patient-subnav-label {
  padding: 6px 20px 2px 52px;
  color: var(--muted);
  font: 500 11px/1.4 var(--font-body);
}
.sub-nav-item { padding-left: 36px; min-height: 36px; font-size: 13px; }
.sub-dot { width: 5px; height: 5px; border-radius: 50%; background: currentColor; opacity: .65; margin-left: 4px; }
.notification-wrap { position: relative; }
.notification-badge {
  position: absolute;
  top: -4px;
  right: -6px;
  min-width: 16px;
  height: 16px;
  padding: 0 4px;
  border-radius: 999px;
  background: var(--danger, #d92d20);
  color: #fff;
  font-size: 10px;
  line-height: 16px;
  text-align: center;
}
.notification-panel {
  position: absolute;
  right: 0;
  top: 38px;
  z-index: 30;
  width: 300px;
  max-height: 360px;
  overflow: auto;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--surface);
  box-shadow: 0 12px 30px rgba(0,0,0,.12);
}
.notification-title { padding: 12px 14px; font-weight: 700; border-bottom: 1px solid var(--border); }
.notification-item { width: 100%; border: 0; border-bottom: 1px solid var(--border); background: transparent; padding: 10px 14px; text-align: left; display: grid; gap: 4px; cursor: pointer; }
.notification-item strong { font-size: 13px; color: var(--fg); }
.notification-item span { font-size: 12px; color: var(--muted); line-height: 1.5; }
.notification-item.unread { background: rgba(10, 132, 92, .08); }
.notification-empty { padding: 18px; color: var(--muted); text-align: center; font-size: 13px; }
.mobile-toggle { display: none; }
@media (max-width: 1024px) {
  .mobile-toggle { display: inline-grid; }
}
</style>

