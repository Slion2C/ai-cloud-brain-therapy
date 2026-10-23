<template>
  <div class="app-shell">
    <button v-if="!sidebarCollapsed" class="sidebar-backdrop" aria-label="关闭导航" @click="sidebarCollapsed = true" />
    <nav class="sidebar" :class="{ collapsed: sidebarCollapsed, expanded: !sidebarCollapsed }">
      <div class="sidebar-header">
        <router-link to="/" class="sidebar-logo" aria-label="返回运营总览">云</router-link>
        <div class="sidebar-brand"><h1>云脑管理</h1><span>临床运营工作台</span></div>
      </div>
      <div class="sidebar-nav">
        <div class="nav-label">工作域</div>
        <router-link v-for="domain in visibleDomains" :key="domain.id" :to="domain.tabs[0]?.to || domain.entry" class="nav-item domain-nav-item" :class="{ 'domain-active': currentDomain === domain.id }" :title="sidebarCollapsed ? domain.label : undefined" @click="onNavClick">
          <span class="domain-nav-icon">{{ domain.icon }}</span>
          <span class="nav-text"><strong>{{ domain.label }}</strong><small>{{ domain.shortLabel === domain.label ? '运营与数据' : domain.description }}</small></span>
        </router-link>
        <div class="sidebar-note"><span>当前页面</span><strong>{{ currentTabLabel }}</strong></div>
        <router-link to="/login" class="nav-item logout-item" @click="handleLogout"><span class="domain-nav-icon">↪</span><span class="nav-text">退出登录</span></router-link>
      </div>
    </nav>

    <ManagementAssistant v-model="assistantOpen" />
    <div class="main-area">
      <header class="top-header">
        <button class="icon-btn sidebar-toggle" aria-label="切换导航" @click="toggleSidebar"><svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" width="18" height="18"><path d="M3 5h14M3 10h14M3 15h14"/></svg></button>
        <span class="page-title">{{ title }}</span>
        <span class="breadcrumb" v-if="breadcrumb.length"><template v-for="(cr, i) in breadcrumb" :key="i"><router-link :to="cr.to">{{ cr.label }}</router-link><span v-if="i < breadcrumb.length - 1">/</span></template></span>
        <div class="header-spacer" />
        <div class="global-search"><svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5"><circle cx="8.5" cy="8.5" r="5.5"/><path d="m13 13 4 4"/></svg><input v-model="searchTerm" aria-label="全局搜索" placeholder="搜索患者、医生、设备或页面" @keydown.enter="runSearch" /><span v-if="searchTerm && searchResults.length" class="search-result-count">{{ searchResults.length }}</span></div>
        <div class="header-actions"><el-button v-if="canUseAssistant" class="assistant-button" type="primary" plain @click="assistantOpen = true">✧ AI 助手</el-button><div class="admin-info"><div class="admin-avatar">管</div><div class="admin-meta"><div class="admin-name">{{ admin.name || admin.username || '管理员' }}</div><div class="admin-role">{{ admin.roleName || '管理账号' }}</div></div></div></div>
      </header>
      <main class="main-content"><DomainTabs /><slot /></main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { clearAdminSession } from '@/api/client'
import { adminDomains, aiTabs, domainById, findDomain, findTab, statisticsTabs } from '@/config/navigation'
import { hasAdminPermission, permissionForPath } from '@/auth/access'
import ManagementAssistant from './ManagementAssistant.vue'
import DomainTabs from './DomainTabs.vue'

interface BreadcrumbItem { to: string; label: string }
const route = useRoute()
const router = useRouter()
const sidebarCollapsed = ref(window.innerWidth < 1024)
const assistantOpen = ref(false)
const canUseAssistant = hasAdminPermission('admin:ai:operate')
const searchTerm = ref('')
const admin = (() => { try { return JSON.parse(localStorage.getItem('adminInfo') || '{}') } catch { return {} } })()
const visibleDomains = computed(() => adminDomains
  .map(domain => ({ ...domain, tabs: domain.tabs.filter(tab => hasAdminPermission(permissionForPath(tab.to))) }))
  .filter(domain => domain.tabs.length))
const visibleAiTabs = computed(() => aiTabs.filter(tab => hasAdminPermission(permissionForPath(tab.to))))
const visibleStatisticsTabs = computed(() => statisticsTabs.filter(tab => hasAdminPermission(permissionForPath(tab.to))))
const searchIndex = computed(() => [...visibleDomains.value.flatMap(domain => domain.tabs), ...visibleAiTabs.value, ...visibleStatisticsTabs.value])
const searchResults = computed(() => { const keyword = searchTerm.value.trim().toLowerCase(); if (!keyword) return []; return searchIndex.value.filter(item => item.label.toLowerCase().includes(keyword) || item.to.toLowerCase().includes(keyword)).slice(0, 8) })
const currentDomain = computed(() => (route.meta?.domain as string) || findDomain(route.path))
const currentTabLabel = computed(() => (route.meta?.title as string) || findTab(route.path)?.label || domainById(currentDomain.value).label)
const title = computed(() => (route.meta?.title as string) || currentTabLabel.value)
const breadcrumb = computed<BreadcrumbItem[]>(() => (route.meta?.breadcrumb as BreadcrumbItem[]) || [])
let narrow = window.innerWidth < 1024
function onResize() { const next = window.innerWidth < 1024; if (next !== narrow) sidebarCollapsed.value = next; narrow = next }
function toggleSidebar() { sidebarCollapsed.value = !sidebarCollapsed.value }
function onNavClick() { if (window.innerWidth < 1024) sidebarCollapsed.value = true }
function runSearch() { const result = searchResults.value[0]; if (result) { router.push(result.to); searchTerm.value = '' } else if (searchTerm.value.trim()) ElMessage.info('没有匹配的页面，请尝试患者、设备或业务名称') }
function handleLogout() { clearAdminSession(); router.push('/login') }
function showToast(msg: string, type: string = 'info') { if (type === 'success') ElMessage.success(msg); else if (type === 'error') ElMessage.error(msg); else ElMessage.info(msg) }
onMounted(() => window.addEventListener('resize', onResize))
onBeforeUnmount(() => window.removeEventListener('resize', onResize))
defineExpose({ showToast })
</script>

<style scoped>
.sidebar-brand { min-width:0; display:flex; flex-direction:column; gap:2px; }
.sidebar-brand span { color:#91a99e; font-size:9px; white-space:nowrap; }
.domain-nav-item { min-height:48px; align-items:flex-start; gap:10px; }
.domain-nav-item.domain-active { color:var(--accent); background:var(--accent-soft); }
.domain-nav-icon { width:20px; flex:0 0 20px; text-align:center; font-size:18px; line-height:20px; }
.domain-nav-item .nav-text { display:flex; flex-direction:column; gap:2px; min-width:0; line-height:1.25; }
.domain-nav-item .nav-text strong { font-size:13px; font-weight:650; }
.domain-nav-item .nav-text small { color:inherit; opacity:.68; font-size:9px; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }
.sidebar-note { margin:12px 8px 4px; padding:11px 12px; border:1px solid var(--border); border-radius:8px; background:var(--accent-light); color:var(--muted); font-size:10px; }
.sidebar-note span,.sidebar-note strong { display:block; }
.sidebar-note strong { margin-top:4px; color:var(--fg); font-size:12px; }
.logout-item { margin-top:auto; }
.global-search { display:flex; align-items:center; gap:7px; width:min(290px,25vw); min-width:170px; height:32px; padding:0 9px; border:1px solid var(--border); border-radius:7px; background:var(--bg); color:var(--muted); }
.global-search svg { width:15px; height:15px; flex:none; }
.global-search input { width:100%; min-width:0; border:0; outline:0; background:transparent; color:var(--fg); font-size:12px; }
.global-search input::placeholder { color:var(--muted); }
.search-result-count { display:grid; place-items:center; min-width:18px; height:18px; border-radius:9px; background:var(--accent-soft); color:var(--accent); font-size:10px; }
.sidebar-toggle { display:grid; }
@media (min-width:1024px) { .sidebar.collapsed .sidebar-brand,.sidebar.collapsed .domain-nav-item .nav-text,.sidebar.collapsed .sidebar-note { display:none; } .sidebar.collapsed .domain-nav-item { justify-content:center; } }
@media (max-width:900px) { .global-search { width:190px; } .assistant-button { padding-inline:8px; } }
@media (max-width:767px) { .sidebar { z-index:110; } .sidebar.expanded { transform:translateX(0); } .sidebar.collapsed { transform:translateX(-100%); width:224px; } .global-search { display:none; } .top-header { padding-inline:12px; } .page-title { overflow:hidden; text-overflow:ellipsis; } .assistant-button { font-size:12px; } }
</style>
