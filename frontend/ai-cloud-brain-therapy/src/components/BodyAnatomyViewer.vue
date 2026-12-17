<script setup lang="ts">
import SharedBodyAnatomyViewer from '@cloud-brain/body-markers/BodyAnatomyViewer.vue'
import type { AnatomyPart, BodyMarker } from '@/body-anatomy/types'

defineOptions({ name: 'BodyAnatomyViewer' })
defineProps<{ markers: BodyMarker[]; catalog: AnatomyPart[] }>()
const emit = defineEmits<{ 'select-part': [id: string] }>()
</script>

<template>
  <SharedBodyAnatomyViewer :markers="markers" :catalog="catalog" @select-part="emit('select-part', $event)" />
</template>
