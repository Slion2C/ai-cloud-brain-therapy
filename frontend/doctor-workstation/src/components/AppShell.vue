<template>
  <div class="app-shell">
    <nav class="sidebar" :class="{ collapsed: sidebarCollapsed }">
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
        <span class="page-title">{{ title }}</span>
        <span class="breadcrumb" v-if="breadcrumb.length">
          <template v-for="(cr, i) in breadcrumb" :key="i">
            <router-link :to="cr.to">{{ cr.label }}</router-link>
            <span v-if="i < breadcrumb.length - 1">/</span>
          </template>
        </span>
        <div class="header-spacer"></div>
        <div class="header-actions">
          <div class="role-switcher">
            <select class="role-select" v-model="currentRole">
              <option v-for="r in ROLES" :key="r.id" :value="r.id">{{ r.label }}</option>
            </select>
          </div>
          <button class="icon-btn" @click="showToast(unreadCount > 0 ? `未读 ${unreadCount} 条通知` : '暂无新通知','info')" title="通知">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="18" height="18"><path d="M10 2a6 6 0 0 0-6 6v3l-1 2h14l-1-2V8a6 6 0 0 0-6-6zM8 16a2 2 0 1 0 4 0"/></svg>
            <span v-if="unreadCount > 0" class="dot"></span>
          </button>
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
import { ref, computed, watch, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useRole } from '@/composables/useRole'
import { getDoctorInfo, fetchNotifications } from '@/api/client'

const route = useRoute()
const router = useRouter()
const sidebarCollapsed = ref(false)
const toastVisible = ref(false)
const toastMsg = ref('')
const toastType = ref('info')
const unreadCount = ref(0)

const title = computed(() => route.meta?.title || '')
const breadcrumb = computed<Array<{ to: string; label: string }>>(() => (route.meta?.breadcrumb as any) || [])

const { currentRole, ROLES } = useRole()
const doctorInfo = computed(() => getDoctorInfo())

const doctorName = computed(() => doctorInfo.value?.name || '张明远')
const doctorTitle = computed(() => {
  const info = doctorInfo.value
  if (!info) return '主任医师 · 神经内科'
  return `${info.title || ''} · ${info.departmentName || ''}`
})
const doctorAvatar = computed(() => doctorName.value[0] || '张')
const ROLE_HOME = {
  doctor: '/dashboard',
  exam: '/exam-orders',
  lab: '/lab-orders',
  pharmacy: '/pharmacy-dispense',
}
watch(currentRole, (role) => {
  const target = ROLE_HOME[role]
  if (target && route.path !== target) {
    router.push(target)
  }
})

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
}

// 按角色定义侧边栏导航
const ROLE_NAV = {
  doctor: {
    label: '门诊工作',
    items: [
      { id: 'dashboard', label: '仪表盘', to: '/dashboard', badge: 0, icon: ICONS.dashboard },
      { id: 'workbench', label: '门诊工作台', to: '/workbench', badge: 0, icon: ICONS.dashboard },
      { id: 'patient-list', label: '候诊', to: '/patient-list', badge: 8, icon: ICONS.queue },
      { id: 'medical-records', label: '病历', to: '/medical-records', badge: 0, icon: ICONS.records },
      { id: 'prescription', label: '处方', to: '/prescription', badge: 5, icon: ICONS.prescription },
    ],
  },
  exam: {
    label: '检查工作',
    items: [
      { id: 'exam-orders', label: '检查申请', to: '/exam-orders', badge: 0, icon: ICONS.orders },
      { id: 'exam-manage', label: '检查管理', to: '/lab-manage', badge: 0, icon: ICONS.manage },
      { id: 'result-entry', label: '结果录入', to: '/result-entry', badge: 0, icon: ICONS.entry },
    ],
  },
  lab: {
    label: '检验工作',
    items: [
      { id: 'lab-orders', label: '检验申请', to: '/lab-orders', badge: 0, icon: ICONS.orders },
      { id: 'lab-test-manage', label: '检验管理', to: '/lab-test-manage', badge: 0, icon: ICONS.manage },
      { id: 'lab-result-entry', label: '结果录入', to: '/lab-result-entry', badge: 0, icon: ICONS.entry },
    ],
  },
  pharmacy: {
    label: '药房工作',
    items: [
      { id: 'pharmacy-dispense', label: '药房发药', to: '/pharmacy-dispense', badge: 0, icon: ICONS.dispense },
      { id: 'pharmacy-return', label: '药房退药', to: '/pharmacy-return', badge: 0, icon: ICONS.return },
      { id: 'pharmacy-inventory', label: '药库管理', to: '/pharmacy-inventory', badge: 0, icon: ICONS.inventory },
      { id: 'pharmacy-transactions', label: '交易记录', to: '/pharmacy-transactions', badge: 0, icon: ICONS.transactions },
    ],
  },
}

const navLabel = computed(() => ROLE_NAV[currentRole.value]?.label || '门诊工作')
const navItems = computed(() => ROLE_NAV[currentRole.value]?.items || ROLE_NAV.doctor.items)

function toggleSidebar() { sidebarCollapsed.value = !sidebarCollapsed.value }

function onNavClick() {
  if (window.innerWidth < 1024) sidebarCollapsed.value = true
}

function showToast(msg: string, type: string = 'info') {
  toastMsg.value = msg
  toastType.value = type || 'info'
  toastVisible.value = true
  setTimeout(() => { toastVisible.value = false }, 3000)
}

defineExpose({ showToast })
</script>

<style scoped>
.role-switcher { margin-right: 8px; }
.role-select {
  padding: 5px 10px; border: 1px solid var(--border); border-radius: 6px;
  font: 500 12px/1 var(--font-body); background: var(--surface); color: var(--fg);
  cursor: pointer; outline: none;
}
.role-select:focus { border-color: var(--accent); }

/* 个人中心固定在侧边栏底部 */
.nav-bottom { margin-top: auto; }
</style>
