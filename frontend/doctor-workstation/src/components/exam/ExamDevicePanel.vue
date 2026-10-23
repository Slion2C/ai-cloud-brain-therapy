<template>
  <section class="section-card device-panel" v-loading="loading">
    <h3>检查设备登记</h3>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template v-if="usage">
      <p><strong>{{ usage.deviceName }}</strong> · 执行医生：{{ usage.operatorName || '未记录' }}</p>
      <p>开单医生：{{ usage.doctorName || '未记录' }} · 登记开始：{{ formatTime(usage.usedAt) }}</p>
      <p v-if="usage.completedAt">完成报告：{{ formatTime(usage.completedAt) }}</p>
    </template>
    <template v-else-if="status === 'PENDING' || status === 'PROCESSING'">
      <p>{{ status === 'PENDING' ? '请核对本次检查实际使用的设备。开始后自动关联患者、检查单和执行医生。' : '该检查尚未关联设备。登记仅从当前时间开始，不回填历史使用时长。' }}</p>
      <DeviceMatchSelect
        v-model="selectedDevice"
        :devices="devices"
        :item-name="availability.itemName"
        :group-name="availability.requiredGroupName"
        :total-count="availability.totalCount"
        :available-count="availability.availableCount"
        :busy-count="availability.busyCount"
        :unavailable-count="availability.unavailableCount"
        :required-device-count="availability.requiredDeviceCount"
        :disabled="saving || !!error"
      />
      <el-button :disabled="!selectedDevice || !!error || loading" :loading="saving" type="primary" @click="save">
        {{ status === 'PENDING' ? '确认设备并开始检查' : '登记当前使用设备' }}
      </el-button>
      <p v-if="!loading && !error && !devices.length">暂无启用且空闲的设备，请联系设备管理员登记或检查设备状态。</p>
    </template>
    <p v-else-if="!loading && !error">此历史检查未登记设备，无法确认实际使用设备。</p>
    <el-button link :disabled="saving" @click="load">刷新设备状态</el-button>
  </section>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import DeviceMatchSelect from '@/components/device/DeviceMatchSelect.vue'
import {
  bindExamDevice,
  fetchExamDeviceUsage,
  fetchExamDevices,
  startExamOrder,
  type ExamDeviceOption,
  type ExamDeviceUsage,
} from '@/api/client'

const props = defineProps<{ orderId: number; status: string }>()
const emit = defineEmits<{ started: [] }>()
const devices = ref<ExamDeviceOption[]>([])
const availability = ref<{ itemName?: string; requiredGroupName?: string; totalCount?: number; availableCount?: number; busyCount?: number; unavailableCount?: number; requiredDeviceCount?: number; devices: ExamDeviceOption[] }>({ devices: [] })
const usage = ref<ExamDeviceUsage | null>(null)
const selectedDevice = ref<number>()
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const formatTime = (value: string) => value.replace('T', ' ').slice(0, 19)
let version = 0

async function load() {
  const current = ++version
  loading.value = true
  error.value = ''
  selectedDevice.value = undefined
  availability.value = { devices: [] }
  try {
    const record = await fetchExamDeviceUsage(props.orderId)
    const available = !record && ['PENDING', 'PROCESSING'].includes(props.status)
      ? await fetchExamDevices(props.orderId)
      : []
    if (current !== version) return
    usage.value = record
    const normalized = Array.isArray(available) ? { devices: available } : (available || { devices: [] })
    availability.value = {
      ...normalized,
      totalCount: normalized.totalCount ?? normalized.devices.length,
      availableCount: normalized.availableCount ?? normalized.devices.length,
    }
    devices.value = normalized.devices
  } catch (e: any) {
    if (current === version) error.value = e.message || '设备信息加载失败'
  } finally {
    if (current === version) loading.value = false
  }
}

async function save() {
  if (!selectedDevice.value || saving.value) return
  saving.value = true
  try {
    if (props.status === 'PENDING') await startExamOrder(props.orderId, selectedDevice.value)
    else await bindExamDevice(props.orderId, selectedDevice.value)
    ElMessage.success('设备使用已登记')
    await load()
    emit('started')
  } catch (e: any) {
    error.value = e.message || '设备登记失败，请刷新重试'
  } finally {
    saving.value = false
  }
}

watch(() => [props.orderId, props.status], load, { immediate: true })
</script>

<style scoped>
.device-panel { padding: 20px; margin: 16px 0; }
.device-panel h3 { margin: 0 0 12px; }
.device-panel p { color: var(--muted, #65736c); line-height: 1.6; font-size: 13px; }
.device-panel .el-button { margin: 8px; }
</style>
