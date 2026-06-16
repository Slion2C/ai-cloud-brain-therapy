<template>
  <div class="app-shell">
    <nav class="sidebar" :class="{ collapsed: sidebarCollapsed }">
      <div class="sidebar-header">
        <div class="sidebar-logo">+</div>
        <h1>云脑诊疗</h1>
      </div>
      <div class="sidebar-nav">
        <div class="nav-label">门诊工作</div>
        <router-link v-for="item in filteredNavItems" :key="item.id" :to="item.to" class="nav-item" @click="onNavClick">
          <svg v-html="item.icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" />
          <span class="nav-text">{{ item.label }}</span>
          <span v-if="item.badge" class="badge-count">{{ item.badge }}</span>
        </router-link>
        <router-link to="/profile" class="nav-item" style="margin-top:auto;" @click="onNavClick">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="10" cy="8" r="3"/><path d="M3 17c1-3 4-5 7-5s6 2 7 5"/></svg>
          <span class="nav-text">个人中心</span>
        </router-link>
      </div>
    </nav>

    <div class="main-area">
      <header class="top-header">
        <button class="icon-btn" @click="toggleSidebar" style="display:none;" id="sidebar-toggle">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="18" height="18"><path d="M3 5h14M3 10h14M3 15h14"/></svg>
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
          <div class="role-switcher">
            <select class="role-select" v-model="currentRole">
              <option v-for="r in ROLES" :key="r.id" :value="r.id">{{ r.label }}</option>
            </select>
          </div>
          <button class="icon-btn" @click="showToast('暂无新通知','info')" title="通知">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="18" height="18"><path d="M10 2a6 6 0 0 0-6 6v3l-1 2h14l-1-2V8a6 6 0 0 0-6-6zM8 16a2 2 0 1 0 4 0"/></svg>
            <span class="dot"></span>
          </button>
          <div class="doctor-info">
            <div class="doctor-avatar">张</div>
            <div class="doctor-meta">
              <div class="doctor-name">张明远</div>
              <div class="doctor-role">主任医师 · 神经内科</div>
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

<script setup>
import { ref, computed } from 'vue'
import { useRoute } from 'vue-router'
import { useRole } from '@/composables/useRole'

const route = useRoute()
const sidebarCollapsed = ref(false)
const toastVisible = ref(false)
const toastMsg = ref('')
const toastType = ref('info')

const title = computed(() => route.meta?.title || '')
const breadcrumb = computed(() => route.meta?.breadcrumb || [])

const { currentRole, ROLES } = useRole()

const roleNavMap = {
  doctor: ['patient-list', 'medical-records', 'exam-order', 'lab-order', 'consultation', 'exam-results', 'lab-results', 'outpatient-confirm', 'prescription'],
  exam: ['exam-orders', 'result-entry', 'lab-manage'],
  lab: ['lab-orders', 'lab-result-entry', 'lab-test-manage'],
  pharmacy: ['pharmacy-dispense', 'pharmacy-return', 'pharmacy-inventory', 'pharmacy-transactions'],
}

const filteredNavItems = computed(() => {
  const allowed = roleNavMap[currentRole.value] || []
  return navItems.filter(item => allowed.includes(item.id))
})

const navItems = [
  { id: 'patient-list', label: '患者查看', to: '/patient-list', badge: 8,
    icon: '<circle cx="10" cy="7" r="3.5"/><path d="M3 18c1.2-3 4-5 7-5s5.8 2 7 5"/>' },
  { id: 'medical-records', label: '病历首页', to: '/medical-records', badge: 0,
    icon: '<path d="M5 3h10a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z"/><path d="M8 7h4M8 11h4M8 15h2"/>' },
  { id: 'exam-order', label: '检查申请', to: '/orders/exam/create', badge: 0,
    icon: '<path d="M4 3h12v14H4z"/><circle cx="10" cy="10" r="2"/><path d="M10 8v4M8 10h4"/>' },
  { id: 'lab-order', label: '检验申请', to: '/orders/lab/create', badge: 0,
    icon: '<rect x="4" y="3" width="12" height="14" rx="1"/><path d="M8 7v6M12 7v6M7 10h6"/>' },
  { id: 'consultation', label: '看诊记录', to: '/consultation-record', badge: 0,
    icon: '<path d="M14 2H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2z"/><path d="M9 13l-2-2M9 13l3-3M13 8l-2 2"/><path d="M8 8h.5M11 8h.5"/>' },
  { id: 'exam-results', label: '检查结果', to: '/results/exam', badge: 0,
    icon: '<circle cx="10" cy="10" r="7"/><path d="M10 7v4"/><path d="M10 14v.5"/>' },
  { id: 'lab-results', label: '检验结果', to: '/results/lab', badge: 0,
    icon: '<path d="M6 3h8l2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5l2-2z"/><path d="M8 9h4M8 13h4"/>' },
  { id: 'outpatient-confirm', label: '门诊确认', to: '/outpatient-confirm', badge: 0,
    icon: '<path d="M5 12l3 3 7-7"/><circle cx="10" cy="10" r="7"/>' },
  { id: 'prescription', label: '开始处方', to: '/prescription', badge: 0,
    icon: '<rect x="5" y="2" width="10" height="16" rx="2"/><path d="M9 8l2 2 2-2M10 10v4"/>' },
  // 检查医生专用
  { id: 'exam-orders', label: '检查申请', to: '/exam-orders', badge: 0,
    icon: '<path d="M4 3h12v14H4z"/><circle cx="10" cy="10" r="2"/><path d="M10 8v4M8 10h4"/>' },
  { id: 'result-entry', label: '结果录入', to: '/result-entry', badge: 0,
    icon: '<path d="M5 3h10a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z"/><path d="M8 10l2 2 3-3M8 15l2 2 3-3"/>' },
  { id: 'lab-manage', label: '检查管理', to: '/lab-manage', badge: 0,
    icon: '<rect x="4" y="3" width="12" height="14" rx="1"/><path d="M8 7v6M12 7v6M7 10h6"/>' },
  // 检验医生专用
  { id: 'lab-orders', label: '检验申请', to: '/lab-orders', badge: 0,
    icon: '<rect x="4" y="3" width="12" height="14" rx="1"/><path d="M8 7v6M12 7v6M7 10h6"/>' },
  { id: 'lab-result-entry', label: '结果录入', to: '/lab-result-entry', badge: 0,
    icon: '<path d="M5 3h10a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z"/><path d="M8 10l2 2 3-3M8 15l2 2 3-3"/>' },
  { id: 'lab-test-manage', label: '检验管理', to: '/lab-test-manage', badge: 0,
    icon: '<path d="M6 3h8l2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5l2-2z"/><path d="M8 9h4M8 13h4"/>' },
  // 药房专用
  { id: 'pharmacy-dispense', label: '药房发药', to: '/pharmacy-dispense', badge: 0,
    icon: '<rect x="5" y="2" width="10" height="16" rx="2"/><path d="M5 8h10"/><path d="M10 12v4"/>' },
  { id: 'pharmacy-return', label: '药房退药', to: '/pharmacy-return', badge: 0,
    icon: '<path d="M4 10l3-3 3 3M7 7v8"/><rect x="3" y="4" width="14" height="14" rx="2"/>' },
  { id: 'pharmacy-inventory', label: '药库管理', to: '/pharmacy-inventory', badge: 0,
    icon: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M3 9h14M9 3v14"/>' },
  { id: 'pharmacy-transactions', label: '交易记录', to: '/pharmacy-transactions', badge: 0,
    icon: '<path d="M3 5h14M3 12h14M3 19h10"/><circle cx="17" cy="17" r="3"/><path d="M19 17h-4"/>' },
]

function toggleSidebar() { sidebarCollapsed.value = !sidebarCollapsed.value }

function onNavClick() {
  if (window.innerWidth < 1024) sidebarCollapsed.value = true
}

function showToast(msg, type) {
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
</style>
