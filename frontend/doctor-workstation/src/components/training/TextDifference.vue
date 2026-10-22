<template>
  <span class="text-diff"><template v-if="text">{{ text }}<small v-if="hasDifference" class="difference-note" title="字面表述不同不代表医学判断错误">文字不同</small></template><template v-else>—</template></span>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import { textDifference } from '@/utils/trainingTextDiff'
const props = defineProps<{ text: string; other: string }>()
const segments = computed(() => textDifference(props.text, props.other))
const hasDifference = computed(() => segments.value.some(part => part.different))
</script>
<style scoped>
.text-diff { white-space: pre-wrap; overflow-wrap: anywhere; line-height: 1.8; }
.difference-note { display: inline-block; margin-left: 6px; color: var(--muted, #64756c); background: #f1f4f2; border-radius: 3px; padding: 0 4px; font-size: 10px; white-space: nowrap; }
</style>
