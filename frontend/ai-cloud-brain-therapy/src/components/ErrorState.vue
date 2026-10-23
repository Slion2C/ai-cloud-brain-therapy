<template>
  <div class="error-state">
    <p>{{ text }}</p>
    <slot />
  </div>
</template>

<script setup lang="ts">
// @ts-nocheck
defineProps({
  text: { type: String, default: '操作失败，请重试' }
})
</script>
