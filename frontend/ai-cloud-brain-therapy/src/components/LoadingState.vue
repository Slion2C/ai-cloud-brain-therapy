<template>
  <div class="state-container">
    <div class="spinner" :style="large ? 'width:40px;height:40px;border-width:3px' : ''"></div>
    <p v-if="text" style="color: var(--muted); margin-top: 16px;">{{ text }}</p>
  </div>
</template>

<script setup lang="ts">
// @ts-nocheck
defineProps({
  text: { type: String, default: '' },
  large: { type: Boolean, default: false }
})
</script>

<style scoped>
.state-container { text-align: center; padding: 80px 0; display: flex; flex-direction: column; align-items: center; }
</style>
