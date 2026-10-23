<template>
  <div
    class="sch-card"
    :class="cardClass"
    role="button"
    :tabindex="schedule.enabled ? 0 : -1"
    :aria-label="cardAriaLabel"
    @click="onClick"
    @keydown.enter.prevent="onClick"
    @keydown.space.prevent="onClick"
  >
    <div class="sch-head">
      <div class="sch-doctor">{{ schedule.doctorName }}</div>
      <el-popconfirm
        v-if="schedule.enabled"
        :title="`删除 ${schedule.doctorName} ${schedule.scheduleDate} ${schedule.timeSlot} 的排班？`"
        confirm-button-text="删除"
        cancel-button-text="取消"
        width="260"
        @confirm.stop="onDelete"
      >
        <template #reference>
          <button class="sch-delete" type="button" aria-label="删除" @click.stop>×</button>
        </template>
      </el-popconfirm>
    </div>
    <div class="sch-meta">
      <span class="sch-dept">{{ schedule.departmentName }}</span>
      <span v-if="!schedule.enabled" class="sch-tag">已停诊</span>
    </div>
    <div class="sch-progress" :class="progressClass">
      <div class="fill" :style="{ width: progressPercent + '%' }"></div>
    </div>
    <div class="sch-foot">
      <span class="sch-count">{{ booked }}/{{ schedule.totalQuota }}</span>
      <span v-if="!schedule.enabled" class="sch-status-muted">停诊</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { Schedule } from '@/types'

const props = defineProps<{
  schedule: Schedule
}>()

const emit = defineEmits<{
  (e: 'click', schedule: Schedule): void
  (e: 'delete', schedule: Schedule): void
}>()

const booked = computed(() => (props.schedule.totalQuota ?? 0) - (props.schedule.leftQuota ?? 0))
const isFull = computed(() => booked.value >= (props.schedule.totalQuota ?? 0))
const progressPercent = computed(() => {
  const total = props.schedule.totalQuota ?? 1
  return Math.min(100, Math.round((booked.value / total) * 100))
})

const cardClass = computed(() => ({
  disabled: !props.schedule.enabled,
  full: isFull.value,
  'can-click': props.schedule.enabled,
}))

const progressClass = computed(() => ({
  warning: progressPercent.value >= 70 && progressPercent.value < 100,
  full: isFull.value,
}))

const canEdit = computed(() => props.schedule.enabled)
const cardAriaLabel = computed(() =>
  `${props.schedule.doctorName} ${props.schedule.departmentName} ${props.schedule.timeSlot}，已约 ${booked.value} / ${props.schedule.totalQuota}`
)

function onClick(event: Event) {
  if (!props.schedule.enabled) return
  // 阻止冒泡，避免触发外层 cell 的「点击空白格新增」逻辑
  event.stopPropagation()
  emit('click', props.schedule)
}

function onDelete() {
  emit('delete', props.schedule)
}
</script>

<style scoped>
.sch-card {
  position: relative;
  background: var(--surface);
  border: 1px solid var(--border);
  border-left: 3px solid var(--accent);
  border-radius: var(--radius-sm);
  padding: 6px 8px;
  font-size: 12px;
  cursor: pointer;
  transition: box-shadow 0.15s, border-color 0.15s, transform 0.05s;
  outline: none;
}
.sch-card.can-click:hover { box-shadow: var(--shadow-sm); border-color: var(--accent); }
.sch-card.can-click:active { transform: translateY(1px); }
.sch-card:focus-visible { box-shadow: 0 0 0 2px var(--accent-soft); border-color: var(--accent); }

.sch-card.disabled {
  background: var(--fg-soft);
  border-left-color: var(--muted);
  opacity: 0.65;
  cursor: not-allowed;
}
.sch-card.full { border-left-color: var(--warning); }

.sch-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 4px;
}
.sch-doctor {
  font: 600 12px/1.3 var(--font-body);
  color: var(--fg);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
  min-width: 0;
}

.sch-delete {
  width: 18px;
  height: 18px;
  border: 0;
  background: transparent;
  border-radius: 4px;
  cursor: pointer;
  color: var(--muted);
  font-size: 14px;
  line-height: 1;
  display: none;
  flex-shrink: 0;
  padding: 0;
}
.sch-card.can-click:hover .sch-delete,
.sch-delete:focus-visible { display: inline-flex; align-items: center; justify-content: center; }
.sch-delete:hover { background: var(--danger-soft); color: var(--danger); }

.sch-meta {
  display: flex;
  align-items: center;
  gap: 4px;
  margin: 2px 0 5px;
  min-height: 14px;
}
.sch-dept {
  font: 400 10px/1.2 var(--font-body);
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
  min-width: 0;
}
.sch-tag {
  font: 500 9px/1 var(--font-body);
  color: var(--muted);
  background: var(--fg-soft);
  padding: 2px 5px;
  border-radius: 3px;
  flex-shrink: 0;
}

.sch-progress {
  height: 3px;
  background: var(--border);
  border-radius: 2px;
  overflow: hidden;
}
.sch-progress .fill {
  height: 100%;
  background: var(--accent);
  border-radius: 2px;
  transition: width 0.3s ease;
}
.sch-progress.warning .fill { background: var(--warning); }
.sch-progress.full .fill { background: var(--danger); }

.sch-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 4px;
  font: 400 10px/1 var(--font-mono);
  color: var(--muted);
}
.sch-status-muted { color: var(--muted); }
</style>