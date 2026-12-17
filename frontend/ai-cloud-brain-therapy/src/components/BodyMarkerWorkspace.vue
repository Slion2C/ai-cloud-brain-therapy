<script setup lang="ts">
import SharedBodyMarkerWorkspace from '@cloud-brain/body-markers/BodyMarkerWorkspace.vue'
import { useBodyMarkers } from '@/composables/useBodyMarkers'

defineOptions({ name: 'BodyMarkerWorkspace' })
defineProps<{ registrationId: string | number; mode?: 'patient' | 'doctor'; patientName?: string }>()
const api = useBodyMarkers()
</script>

<template>
  <SharedBodyMarkerWorkspace :registration-id="registrationId" :mode="mode" :patient-name="patientName" :api="api" />
</template>
