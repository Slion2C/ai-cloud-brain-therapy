<template>
  <div class="app-shell">
    <nav class="sidebar" :class="{ collapsed: sidebarCollapsed }">
      <div class="sidebar-header">
        <div class="sidebar-logo">+</div>
        <h1>云脑诊疗</h1>
      </div>
      <div class="sidebar-nav">
        <div class="nav-label">导航</div>
        <router-link v-for="item in filteredNavItems" :key="item.id" :to="item.to" class="nav-item" @click="onNavClick">
          <svg v-html="item.icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" />
          <span class="nav-text">{{ item.label }}</span>
          <span v-if="item.badge" class="badge-count">{{ item.badge }}</span>
        </router-link>
        <div class="nav-label" style="margin-top:6px;">工作</div>
        <router-link v-for="item in filteredWorkItems" :key="item.id" :to="item.to" class="nav-item" @click="onNavClick">
          <svg v-html="item.icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" />
          <span class="nav-text">{{ item.label }}</span>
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
  doctor: ['dashboard', 'patient-list', 'medical-history', 'consultation', 'prescription'],
  lab: ['dashboard'],
  imaging: ['dashboard'],
  pharmacy: ['dashboard'],
}

const filteredNavItems = computed(() => {
  const allowed = roleNavMap[currentRole.value] || []
  return navItems.filter(item => allowed.includes(item.id))
})

const filteredWorkItems = computed(() => {
  const allowed = roleNavMap[currentRole.value] || []
  return workItems.filter(item => allowed.includes(item.id))
})

const navItems = [
  { id: 'dashboard', label: '工作台', to: '/dashboard', badge: 0,
    icon: '<rect x="2" y="2" width="7" height="7" rx="1.5"/><rect x="11" y="2" width="7" height="7" rx="1.5"/><rect x="2" y="11" width="7" height="7" rx="1.5"/><rect x="11" y="11" width="7" height="7" rx="1.5"/>' },
  { id: 'patient-list', label: '患者列表', to: '/patient-list', badge: 3,
    icon: '<path d="M4 4h12M4 10h12M4 16h8"/>' },
  { id: 'medical-history', label: '历史病历', to: '/medical-history', badge: 0,
    icon: '<path d="M4 4h12M4 10h12M4 16h8"/>' },
]
const workItems = [
  { id: 'consultation', label: '问诊录入', to: '/consultation-record',
    icon: '<path d="M14 2v4H6V2M10 11v4M8 13h4"/><rect x="3" y="4" width="14" height="14" rx="2"/>' },
  { id: 'prescription', label: '处方开具', to: '/prescription',
    icon: '<path d="M12 4v12M6 10h12"/>' },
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
