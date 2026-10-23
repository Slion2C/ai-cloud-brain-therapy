<template>
  <AdminShell v-if="route.meta?.layout !== 'blank'">
    <router-view />
  </AdminShell>
  <router-view v-else />
</template>

<script setup>
import { useRoute } from 'vue-router'
import AdminShell from '@/components/AdminShell.vue'

const route = useRoute()
</script>
