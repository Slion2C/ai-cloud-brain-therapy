<template>
  <DefaultLayout v-if="route.meta?.layout !== 'blank'">
    <router-view />
  </DefaultLayout>
  <router-view v-else />
</template>

<script setup lang="ts">
import { useRoute } from 'vue-router'
import DefaultLayout from '@/components/DefaultLayout.vue'
import { useAppStore } from '@/stores/useAppStore'

const route = useRoute()
const appStore = useAppStore()
appStore.hydrate()
</script>
