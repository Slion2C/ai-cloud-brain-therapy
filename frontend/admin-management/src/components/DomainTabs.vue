<template>
  <section v-if="tabs.length" class="domain-context" aria-label="当前工作域">
    <div class="domain-context-heading">
      <div>
        <span class="domain-context-eyebrow">{{ domain.label }}</span>
        <h2>{{ title }}</h2>
        <p>{{ description }}</p>
      </div>
      <div class="domain-context-actions"><slot name="actions" /></div>
    </div>
    <nav class="domain-tabs" :aria-label="`${domain.label}页面`">
      <router-link v-for="tab in tabs" :key="tab.id" :to="tab.to" class="domain-tab" :class="{ active: isActive(tab.to) }">
        <span>{{ tab.label }}</span>
        <small v-if="tab.description">{{ tab.description }}</small>
      </router-link>
    </nav>
  </section>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { domainById, findDomain, findTab, tabsForRoute } from '@/config/navigation'
import { hasAdminPermission, permissionForPath } from '@/auth/access'

const route = useRoute()
const domain = computed(() => domainById((route.meta?.domain as string) || findDomain(route.path)))
const tabs = computed(() => tabsForRoute(route.path, route.meta?.tabGroup as string | undefined)
  .filter(tab => hasAdminPermission(permissionForPath(tab.to))))
const currentTab = computed(() => findTab(route.path))
const title = computed(() => (route.meta?.title as string) || currentTab.value?.label || domain.value.label)
const description = computed(() => (route.meta?.description as string) || currentTab.value?.description || domain.value.description)

function isActive(path: string) {
  return path === '/' ? route.path === '/' : route.path === path || route.path.startsWith(`${path}/`)
}
</script>

<style scoped>
.domain-context { margin-bottom: 22px; }
.domain-context-heading { display:flex; align-items:flex-end; justify-content:space-between; gap:20px; margin-bottom:16px; }
.domain-context-eyebrow { color:var(--accent); font-size:11px; font-weight:700; letter-spacing:.08em; }
.domain-context h2 { margin:6px 0 3px; font-size:23px; line-height:1.3; }
.domain-context p { color:var(--muted); font-size:12px; line-height:1.6; }
.domain-context-actions { flex-shrink:0; }
.domain-tabs { display:flex; gap:3px; overflow-x:auto; padding:4px; border:1px solid var(--border); border-radius:10px; background:var(--surface); scrollbar-width:thin; }
.domain-tab { display:flex; flex-direction:column; gap:2px; min-width:max-content; padding:9px 14px; border-radius:7px; color:var(--muted); text-decoration:none; font-size:13px; white-space:nowrap; transition:background .15s,color .15s; }
.domain-tab small { color:inherit; font-size:10px; opacity:.8; }
.domain-tab:hover { color:var(--fg); background:var(--accent-light); text-decoration:none; }
.domain-tab.active { color:var(--accent); background:var(--accent-soft); font-weight:650; }
@media (max-width: 640px) { .domain-context-heading { align-items:flex-start; flex-direction:column; gap:10px; } .domain-context h2 { font-size:20px; } .domain-tabs { margin-inline:-4px; border-radius:8px; } .domain-tab { padding:8px 11px; } }
</style>
