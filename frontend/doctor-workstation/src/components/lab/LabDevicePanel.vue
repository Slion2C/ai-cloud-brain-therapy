<template>
  <section class="section-card lab-device-panel" v-loading="loading" aria-label="检验设备登记">
    <header><div><h2>检验设备匹配</h2><p>先选择本项目实际使用的检验设备，再开始采样和录入。</p></div><span class="lab-device-panel__badge">检验</span></header>
    <p v-if="error" class="lab-device-panel__error" role="alert">{{ error }}</p>
    <DeviceMatchSelect
      v-model="selectedDevice"
      :devices="availability.devices"
      :item-name="availability.itemName"
      :group-name="availability.requiredGroupName"
      :total-count="availability.totalCount"
      :available-count="availability.availableCount"
      :busy-count="availability.busyCount"
      :unavailable-count="availability.unavailableCount"
      :required-device-count="availability.requiredDeviceCount"
      :disabled="saving || !!error"
      label="实际使用检验设备"
      placeholder="选择匹配的检验设备"
    />
    <button class="primary" :disabled="!selectedDevice || saving || loading || !!error" @click="start">
      {{ saving ? '正在开始…' : '确认设备并开始检验' }}
    </button>
    <button class="lab-device-panel__refresh" :disabled="saving" @click="load">刷新设备状态</button>
  </section>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { labApi } from '@/api/lab'
import DeviceMatchSelect from '@/components/device/DeviceMatchSelect.vue'
import type { ExamDeviceAvailability } from '@/api/client'

const props = defineProps<{ orderId: number }>()
const emit = defineEmits<{ started: [] }>()
const empty = (): ExamDeviceAvailability => ({ devices: [], totalCount: 0, availableCount: 0 })
const availability = ref<ExamDeviceAvailability>(empty())
const selectedDevice = ref<number>()
const loading = ref(false)
const saving = ref(false)
const error = ref('')
let serial = 0
async function load() {
  const current = ++serial
  loading.value = true; error.value = ''; selectedDevice.value = undefined
  try { const result = await labApi.deviceAvailability(props.orderId); if (current === serial) availability.value = { ...result, devices: result.devices || [] } }
  catch (e: any) { if (current === serial) error.value = e?.message || '检验设备信息加载失败' }
  finally { if (current === serial) loading.value = false }
}
async function start() {
  if (!selectedDevice.value || saving.value) return
  saving.value = true; error.value = ''
  try { await labApi.startOrder(props.orderId, selectedDevice.value); emit('started') }
  catch (e: any) { error.value = e?.message || '设备登记失败，请刷新重试' }
  finally { saving.value = false }
}
watch(() => props.orderId, load, { immediate: true })
</script>

<style scoped>
.lab-device-panel { padding: 18px 20px; margin: 16px 0; }
.lab-device-panel header { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; margin-bottom: 8px; }
.lab-device-panel h2 { margin: 0; font-size: 16px; }
.lab-device-panel p { margin: 5px 0 12px; color: var(--el-text-color-secondary, #909399); font-size: 13px; }
.lab-device-panel__badge { padding: 3px 8px; border-radius: 999px; color: #206c89; background: #e8f6fb; font-size: 12px; }
.lab-device-panel__error { color: #b42318 !important; }
.lab-device-panel .primary { margin: 12px 8px 0 0; }
.lab-device-panel__refresh { border: 0; background: transparent; color: var(--el-color-primary, #409eff); cursor: pointer; }
</style>
