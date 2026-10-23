<template>
  <div class="default-layout">
    <AppHeader />
    <main id="main-content">
      <nav v-if="tabs.length" class="portal-tabs" aria-label="页面分类">
        <router-link v-for="tab in tabs" :key="tab.to" :to="tab.to" :class="{ selected: route.path === tab.to }">{{ tab.label }}</router-link>
      </nav>
      <slot />
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import AppHeader from './AppHeader.vue'
const route = useRoute()
const tabs = computed(() => route.meta.navId === 'records' ? [
  { to: '/records', label: '预约记录' }, { to: '/records/medical', label: '电子病历' },
  { to: '/records/prescriptions', label: '处方记录' }, { to: '/records/test-results', label: '检查与检验' },
] : route.meta.navId === 'health' ? [
  { to: '/profile/health-trends', label: '健康趋势' }, { to: '/profile/lifestyle', label: '健康建议' },
] : [])
</script>

<style scoped>
.default-layout {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}
#main-content {
  flex: 1;
}
</style>
