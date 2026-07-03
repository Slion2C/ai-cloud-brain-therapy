<template>
  <div class="app-shell">
    <nav class="sidebar" :class="{ collapsed: sidebarCollapsed }">
      <div class="sidebar-header">
        <router-link to="/" class="sidebar-logo" style="text-decoration:none;color:#fff;font-size:18px;">⚙</router-link>
        <h1>云脑管理</h1>
      </div>
      <div class="sidebar-nav">
        <template v-for="(group, gi) in navGroups" :key="gi">
          <div v-if="gi > 0" class="nav-label" style="margin-top:8px;">{{ group.label }}</div>
          <div v-else class="nav-label">{{ group.label }}</div>
          <router-link
            v-for="item in group.items"
            :key="item.id"
            :to="item.to"
            class="nav-item"
            @click="onNavClick"
          >
            <svg v-html="item.icon" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" />
            <span class="nav-text">{{ item.label }}</span>
            <span v-if="item.badge" class="badge-count">{{ item.badge }}</span>
          </router-link>
        </template>

        <div class="nav-label" style="margin-top: 8px;">系统</div>
        <router-link to="/system-config" class="nav-item" @click="onNavClick">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="10" cy="10" r="3"/><path d="M10 1v3M10 16v3M1 10h3M16 10h3M3.5 3.5l2.1 2.1M14.4 14.4l2.1 2.1M3.5 16.5l2.1-2.1M14.4 5.6l2.1-2.1"/></svg>
          <span class="nav-text">系统配置</span>
        </router-link>
        <router-link to="/login" class="nav-item" @click="handleLogout">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><path d="M8 3H5a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h3"/><path d="M15 10H8"/><path d="M12 6l4 4-4 4"/></svg>
          <span class="nav-text">退出登录</span>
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
          <button class="icon-btn" @click="showToast('暂无新通知','info')" title="通知">
            <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="18" height="18"><path d="M10 2a6 6 0 0 0-6 6v3l-1 2h14l-1-2V8a6 6 0 0 0-6-6zM8 16a2 2 0 1 0 4 0"/></svg>
            <span class="dot"></span>
          </button>
          <div class="admin-info">
            <div class="admin-avatar">管</div>
            <div class="admin-meta">
              <div class="admin-name">系统管理员</div>
              <div class="admin-role">超级管理员</div>
            </div>
          </div>
        </div>
      </header>
      <div class="main-content">
        <slot />
      </div>
    </div>

  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

interface BreadcrumbItem {
  to: string
  label: string
}

const route = useRoute()
const router = useRouter()
const sidebarCollapsed = ref(false)

const title = computed(() => route.meta?.title || '')
const breadcrumb = computed<BreadcrumbItem[]>(() => (route.meta?.breadcrumb as BreadcrumbItem[]) || [])

const navGroups = [
  {
    label: '运营管理',
    items: [
      { id: 'home', label: '首页概览', to: '/', badge: 0,
        icon: '<rect x="2" y="2" width="7" height="7" rx="1"/><rect x="11" y="2" width="7" height="7" rx="1"/><rect x="2" y="11" width="7" height="7" rx="1"/><rect x="11" y="11" width="7" height="7" rx="1"/>' },
      { id: 'admin-accounts', label: '管理员账号', to: '/admin-accounts', badge: 0,
        icon: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M12 8v4M10 10h4"/><path d="M3 10h2M3 6h2M3 14h2"/>' },
      { id: 'users', label: '患者管理', to: '/users', badge: 0,
        icon: '<circle cx="10" cy="7" r="3.5"/><path d="M3 18c1.2-3 4-5 7-5s5.8 2 7 5"/>' },
      { id: 'doctors', label: '医生管理', to: '/doctors', badge: 0,
        icon: '<path d="M14 2H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h8a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2z"/><path d="M9 13l-2-2M9 13l3-3M13 8l-2 2"/><path d="M8 8h.5M11 8h.5"/>' },
      { id: 'depts', label: '科室管理', to: '/departments', badge: 0,
        icon: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M3 9h14M9 3v14"/>' },
    ],
  },
  {
    label: '业务管理',
    items: [
      { id: 'exam-items', label: '检查项目管理', to: '/exam-items', badge: 0,
        icon: '<circle cx="10" cy="10" r="7"/><path d="M10 7v6M7 10h6"/>' },
      { id: 'lab-items', label: '检验项目管理', to: '/lab-items', badge: 0,
        icon: '<path d="M4 4h16v16H4z"/><path d="M8 4v16M16 4v16M4 8h16M4 16h16"/><circle cx="12" cy="12" r="2"/>' },
      { id: 'drugs', label: '药品管理', to: '/drugs', badge: 0,
        icon: '<rect x="5" y="2" width="10" height="16" rx="2"/><path d="M5 8h10"/><path d="M10 12v4"/>' },
      { id: 'schedules', label: '排班管理', to: '/schedules', badge: 0,
        icon: '<rect x="3" y="4" width="14" height="12" rx="2"/><path d="M3 8h14M8 4v12M3 12h14M16 8v8"/>' },
    ],
  },
  {
    label: '设备管理',
    items: [
      { id: 'device-categories', label: '设备分类', to: '/device-categories', badge: 0,
        icon: '<rect x="3" y="3" width="14" height="14" rx="2"/><path d="M3 9h14M9 3v14"/>' },
      { id: 'devices', label: '设备管理', to: '/devices', badge: 0,
        icon: '<path d="M4 6h16M4 12h16M4 18h16"/><path d="M9 6v12M15 6v12"/>' },
      { id: 'device-maintenance', label: '维保记录', to: '/device-maintenance', badge: 0,
        icon: '<path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z"/><path d="M14 2v6h6"/><path d="M12 18v-4M10 16h4"/>' },
      { id: 'device-usage', label: '使用记录', to: '/device-usage', badge: 0,
        icon: '<circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/>' },
    ],
  },
  {
    label: '统计报表',
    items: [
      { id: 'stat-visits', label: '门诊量趋势', to: '/statistics/visits', badge: 0,
        icon: '<polyline points="22 12 18 12 15 21 9 3 6 12 2 12"/>' },
      { id: 'stat-depts', label: '科室分布', to: '/statistics/departments', badge: 0,
        icon: '<path d="M21 12v-2a5 5 0 0 0-5-5H8a5 5 0 0 0-5 5v2"/><circle cx="12" cy="12" r="3"/><path d="M12 9v6M9 12h6"/>' },
      { id: 'stat-doctors', label: '医生排行', to: '/statistics/doctors', badge: 0,
        icon: '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75"/>' },
      { id: 'stat-prescriptions', label: '处方风险', to: '/statistics/prescriptions', badge: 0,
        icon: '<path d="M12 20h9"/><path d="M16.5 3.5a2.121 2.121 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z"/>' },
    ],
  },
  {
    label: '系统管理',
    items: [
      { id: 'notification-templates', label: '通知模板', to: '/notification-templates', badge: 0,
        icon: '<path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.73 21a2 2 0 0 1-3.46 0"/>' },
      { id: 'notification-audit', label: '通知审计', to: '/notification-audit', badge: 0,
        icon: '<path d="M12 20h9"/><path d="M16.5 3.5a2.121 2.121 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z"/>' },
      { id: 'knowledge', label: '知识库管理', to: '/knowledge-base', badge: 0,
        icon: '<path d="M4 6h16M4 12h16M4 18h12"/><circle cx="18" cy="18" r="3"/><path d="M20 18h-4"/>' },
      { id: 'ai-logs', label: 'AI 调用日志', to: '/ai-logs', badge: 0,
        icon: '<circle cx="10" cy="10" r="7"/><path d="M10 7v4"/><path d="M10 14v.5"/>' },
    ],
  },
  {
    label: '权限管理',
    items: [
      { id: 'rbac-roles', label: '角色管理', to: '/rbac/roles', badge: 0,
        icon: '<path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/>' },
      { id: 'rbac-menus', label: '菜单管理', to: '/rbac/menus', badge: 0,
        icon: '<rect x="3" y="3" width="7" height="7"/><rect x="14" y="3" width="7" height="7"/><rect x="3" y="14" width="7" height="7"/><rect x="14" y="14" width="7" height="7"/>' },
      { id: 'rbac-permissions', label: '权限点管理', to: '/rbac/permissions', badge: 0,
        icon: '<rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>' },
    ],
  },
]

function toggleSidebar() { sidebarCollapsed.value = !sidebarCollapsed.value }

function onNavClick() {
  if (window.innerWidth < 1024) sidebarCollapsed.value = true
}

function handleLogout() {
  router.push('/login')
}

function showToast(msg: string, type: string = 'info') {
  if (type === 'success') ElMessage.success(msg)
  else if (type === 'error') ElMessage.error(msg)
  else ElMessage.info(msg)
}

defineExpose({ showToast })
</script>

<style scoped>
/* Small screen sidebar toggle */
@media (max-width: 1023px) {
  #sidebar-toggle { display: flex !important; }
}
</style>
