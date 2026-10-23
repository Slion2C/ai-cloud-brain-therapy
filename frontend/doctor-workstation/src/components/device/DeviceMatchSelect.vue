<template>
  <div class="device-match" :class="{ 'device-match--empty': !devices.length }">
    <div v-if="groupName || itemName" class="device-match__requirement">
      <div>
        <strong>{{ itemName || '当前项目' }}</strong>
        <span v-if="groupName">设备组：{{ groupName }}</span>
      </div>
      <div class="device-match__counts" aria-label="设备数量">
        <span>可用 {{ availableCount }} 台</span>
        <span v-if="busyCount">占用 {{ busyCount }} 台</span>
        <span v-if="unavailableCount">停用/异常 {{ unavailableCount }} 台</span>
        <span>共 {{ totalCount }} 台</span>
      </div>
    </div>
    <p v-if="totalCount < requiredDeviceCount" class="device-match__warning" role="alert">
      当前项目匹配设备不足，需要至少 {{ requiredDeviceCount }} 台{{ groupName ? `「${groupName}」` : '' }}设备。
    </p>
    <p v-else-if="availableCount < 1" class="device-match__warning" role="alert">
      当前匹配设备暂无空闲设备（共 {{ totalCount }} 台），请刷新或联系设备管理员。
    </p>
    <label class="device-match__field">
      <span class="sr-only">{{ label }}</span>
      <select :value="modelValue ?? ''" :aria-label="label" :disabled="disabled || !devices.length" @change="onChange">
        <option value="">{{ placeholder }}</option>
        <optgroup v-for="group in groupedDevices" :key="group.name" :label="group.name">
          <option v-for="device in group.items" :key="device.deviceId" :value="device.deviceId">
            {{ device.deviceName }} / {{ device.deviceCode }}{{ device.location ? ` / ${device.location}` : '' }}
          </option>
        </optgroup>
      </select>
    </label>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ExamDeviceOption } from '@/api/client'

const props = withDefaults(defineProps<{
  devices: ExamDeviceOption[]
  modelValue?: number
  itemName?: string
  groupName?: string
  totalCount?: number
  availableCount?: number
  busyCount?: number
  unavailableCount?: number
  requiredDeviceCount?: number
  label?: string
  placeholder?: string
  disabled?: boolean
}>(), {
  totalCount: undefined,
  availableCount: undefined,
  busyCount: 0,
  unavailableCount: 0,
  requiredDeviceCount: 1,
  label: '实际使用设备',
  placeholder: '选择匹配的设备',
  disabled: false,
})
const emit = defineEmits<{ 'update:modelValue': [value: number | undefined] }>()
const totalCount = computed(() => props.totalCount ?? props.devices.length)
const availableCount = computed(() => props.availableCount ?? props.devices.length)
const groupedDevices = computed(() => {
  const groups = new Map<string, ExamDeviceOption[]>()
  for (const device of props.devices.filter(item => item.available !== false)) {
    const name = device.groupName || device.categoryName || device.departmentName || '匹配设备'
    const list = groups.get(name) || []
    list.push(device)
    groups.set(name, list)
  }
  return [...groups.entries()].map(([name, items]) => ({ name, items }))
})
function onChange(event: Event) {
  const value = Number((event.target as HTMLSelectElement).value)
  emit('update:modelValue', Number.isFinite(value) && value > 0 ? value : undefined)
}
</script>

<style scoped>
.device-match { display: grid; gap: 10px; max-width: 620px; }
.device-match__requirement { display: flex; justify-content: space-between; gap: 16px; align-items: center; padding: 10px 12px; border: 1px solid var(--el-border-color, #dcdfe6); border-radius: 8px; background: var(--el-fill-color-lighter, #fafafa); }
.device-match__requirement strong { display: block; color: var(--el-text-color-primary, #303133); }
.device-match__requirement span { display: block; margin-top: 3px; color: var(--el-text-color-secondary, #909399); font-size: 12px; }
.device-match__counts { display: flex; gap: 8px; white-space: nowrap; }
.device-match__counts span { margin: 0; padding: 3px 7px; border-radius: 999px; background: #edf8f2; color: #28734a; }
.device-match__warning { margin: 0; padding: 8px 10px; color: #946200; background: #fff8e6; border-radius: 6px; font-size: 12px; }
.device-match__field select { box-sizing: border-box; width: 100%; min-height: 36px; padding: 0 10px; border: 1px solid var(--el-border-color, #dcdfe6); border-radius: 6px; color: var(--el-text-color-primary, #303133); background: var(--el-bg-color, #fff); }
.device-match__field select:focus { outline: 2px solid color-mix(in srgb, #67c23a 35%, transparent); outline-offset: 1px; }
.sr-only { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0, 0, 0, 0); white-space: nowrap; }
@media (max-width: 560px) { .device-match__requirement { align-items: flex-start; flex-direction: column; gap: 8px; } }
</style>
