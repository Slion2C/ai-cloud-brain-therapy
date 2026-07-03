<template>
  <AppShell v-if="route.meta?.layout !== 'blank'">
    <router-view />
  </AppShell>
  <router-view v-else />
</template>

<script setup lang="ts">
import { useRoute } from 'vue-router'
import AppShell from '@/components/AppShell.vue'
import { useAppStore } from '@/stores/useAppStore'

const route = useRoute()
const appStore = useAppStore()
appStore.hydrate()
</script>
