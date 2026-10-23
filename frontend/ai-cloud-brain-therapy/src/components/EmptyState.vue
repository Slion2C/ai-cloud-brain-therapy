<template>
  <div class="empty-state">
    <svg v-if="icon" v-html="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true"></svg>
    <p>{{ text }}</p>
    <slot />
  </div>
</template>

<script setup lang="ts">
// @ts-nocheck
defineProps({
  text: { type: String, required: true },
  icon: { type: String, default: '' }
})
</script>
