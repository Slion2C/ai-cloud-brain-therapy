<template>
  <DefaultLayout v-if="route.meta?.layout !== 'blank'">
    <router-view />
  </DefaultLayout>
  <router-view v-else />
</template>

<script setup>
import { useRoute } from 'vue-router'
import DefaultLayout from '@/components/DefaultLayout.vue'

const route = useRoute()
</script>
