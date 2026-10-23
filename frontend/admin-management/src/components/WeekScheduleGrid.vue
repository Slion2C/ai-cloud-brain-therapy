<template>
  <div class="week-grid" :style="{ '--rows': rowCount }">
    <!-- 左上角空格 -->
    <div class="corner"></div>

    <!-- 列表头：周一 ~ 周日 -->
    <div
      v-for="(date, idx) in weekDates"
      :key="`h-${date}`"
      class="col-header"
      :class="{ today: date === today, weekend: isWeekend(idx) }"
    >
      <span class="col-dow">{{ dowLabels[idx] }}</span>
      <span class="col-date">{{ date.slice(5) }}</span>
    </div>

    <!-- 行：每个时段一行 -->
    <template v-for="slot in timeSlots" :key="slot">
      <div class="row-label">
        <span class="row-name">{{ slotName(slot) }}</span>
        <span class="row-time">{{ slot }}</span>
      </div>
      <div
        v-for="date in weekDates"
        :key="`${date}|${slot}`"
        class="cell"
        :class="{ empty: !cellItems(date, slot).length, today: date === today }"
        role="button"
        :tabindex="0"
        :aria-label="cellAriaLabel(date, slot)"
        @click="onCellClick(date, slot)"
        @keydown.enter.prevent="onCellClick(date, slot)"
        @keydown.space.prevent="onCellClick(date, slot)"
      >
        <ScheduleCard
          v-for="item in cellItems(date, slot)"
          :key="item.scheduleId"
          :schedule="item"
          @click="onCardClick"
          @delete="onCardDelete"
        />
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import ScheduleCard from './ScheduleCard.vue'
import type { Schedule } from '@/types'

const props = defineProps<{
  weekDates: string[]
  timeSlots: string[]
  scheduleMap: Map<string, Schedule[]>
  today: string
}>()

const emit = defineEmits<{
  (e: 'cellClick', payload: { date: string; timeSlot: string }): void
  (e: 'cardClick', schedule: Schedule): void
  (e: 'cardDelete', schedule: Schedule): void
}>()

const dowLabels = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']
const rowCount = computed(() => props.timeSlots.length)

function isWeekend(idx: number): boolean {
  return idx === 5 || idx === 6
}

function slotName(slot: string): string {
  if (slot.startsWith('08')) return '上午'
  if (slot.startsWith('13')) return '下午'
  if (slot.startsWith('18')) return '夜间'
  return slot
}

function cellItems(date: string, slot: string): Schedule[] {
  return props.scheduleMap.get(`${date}|${slot}`) ?? []
}

function cellAriaLabel(date: string, slot: string): string {
  const items = cellItems(date, slot)
  if (!items.length) return `${date} ${slot}，无排班，点击新增`
  return `${date} ${slot}，${items.length} 条排班`
}

function onCellClick(date: string, timeSlot: string) {
  emit('cellClick', { date, timeSlot })
}
function onCardClick(s: Schedule) {
  emit('cardClick', s)
}
function onCardDelete(s: Schedule) {
  emit('cardDelete', s)
}
</script>

<style scoped>
.week-grid {
  display: grid;
  grid-template-columns: 72px repeat(7, minmax(0, 1fr));
  grid-template-rows: 44px repeat(var(--rows, 2), minmax(140px, 1fr));
  gap: 1px;
  background: var(--border);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  overflow: hidden;
}

.corner,
.col-header,
.row-label,
.cell {
  background: var(--surface);
  padding: 8px 10px;
}

.col-header {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  font: 500 12px/1.2 var(--font-body);
  color: var(--muted);
}
.col-header.weekend .col-dow { color: oklch(60% 0.008 160); }
.col-header .col-dow { font: 500 11px/1 var(--font-body); }
.col-header .col-date { font: 600 13px/1.2 var(--font-mono); color: var(--fg); }
.col-header.today {
  background: var(--accent-light);
  position: relative;
}
.col-header.today::before {
  content: '';
  position: absolute;
  left: 0; top: 0; bottom: 0;
  width: 2px;
  background: var(--accent);
}
.col-header.today .col-date { color: var(--accent); }

.row-label {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  background: var(--bg);
}
.row-label .row-name { font: 600 12px/1 var(--font-body); color: var(--fg); }
.row-label .row-time { font: 400 10px/1 var(--font-mono); color: var(--muted); }

.cell {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-height: 140px;
  cursor: pointer;
  transition: background 0.15s;
  outline: none;
  overflow-y: auto;
}
.cell:hover { background: var(--accent-light); }
.cell:focus-visible { background: var(--accent-light); box-shadow: inset 0 0 0 2px var(--accent); }
.cell.today { background: oklch(99% 0.004 160); }
.cell.today:hover { background: var(--accent-light); }

.cell.empty {
  align-items: stretch;
  justify-content: flex-start;
}
.cell.empty::before {
  content: '+ 新增排班';
  align-self: center;
  margin-top: 36px;
  font: 400 11px/1 var(--font-body);
  color: oklch(75% 0.005 160);
  letter-spacing: 0.04em;
}
.cell.empty:hover::before { color: var(--accent); }
</style>