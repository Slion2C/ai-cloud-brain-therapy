<template>
  <section class="profile-section student-id" aria-labelledby="student-id-title">
    <div class="section-heading">
      <div>
        <span class="eyebrow">LEADERBOARD</span>
        <h2 id="student-id-title">排行榜展示名</h2>
      </div>
      <span>排行榜只显示这个展示名</span>
    </div>
    <form class="body" novalidate @submit.prevent="save">
      <p class="current">
        当前展示名：<strong>{{ profile?.displayName ?? '未设置' }}</strong>
        <span v-if="profile"> · 登录账号 <b class="mono">{{ profile.username }}</b>（不可修改）</span>
      </p>
      <label for="student-id-input">新的排行榜展示名</label>
      <div class="row">
        <input
          id="student-id-input"
          v-model="draft"
          type="text"
          maxlength="16"
          autocomplete="off"
          spellcheck="false"
          :disabled="!profile || busy"
          :aria-invalid="error ? 'true' : undefined"
          aria-describedby="student-id-hint student-id-status"
        />
        <button type="submit" class="save" :disabled="!profile || busy || !changed">
          {{ busy ? '保存中' : '保存' }}
        </button>
      </div>
      <p id="student-id-hint" class="hint">{{ DISPLAY_NAME_HINT }}，不可与其他同学重复。请勿使用真实姓名。</p>
      <p id="student-id-status" class="status" :class="{ bad: !!error }" aria-live="polite">{{ error || notice }}</p>
    </form>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { updateDoctorInfo } from '@/api/client'
import { fetchStudentProfile, updateStudentProfile } from '@/composables/useTraining'
import { DISPLAY_NAME_HINT, DISPLAY_NAME_RULE } from '@/types/training'
import type { StudentProfile } from '@/types/training'

const props = defineProps<{ profile?: StudentProfile | null }>()
const emit = defineEmits<{ updated: [profile: StudentProfile] }>()

const profile = ref<StudentProfile | null>(null)
const draft = ref('')
const busy = ref(false)
const error = ref('')
const notice = ref('')
const usesExternalProfile = computed(() => props.profile !== undefined)
const changed = computed(() => !!profile.value && draft.value.trim() !== profile.value.displayName)

function syncProfile(value: StudentProfile | null) {
  profile.value = value
  draft.value = value?.displayName || ''
}

watch(() => props.profile, (value) => {
  if (usesExternalProfile.value) syncProfile(value || null)
}, { immediate: true })

async function load() {
  error.value = ''
  try {
    syncProfile(await fetchStudentProfile())
  } catch (cause) {
    error.value = `排行榜展示名加载失败：${(cause as Error).message || '请稍后重试。'}`
  }
}

async function save() {
  const value = draft.value.trim()
  notice.value = ''
  error.value = ''
  if (!DISPLAY_NAME_RULE.test(value)) {
    error.value = DISPLAY_NAME_HINT
    return
  }
  busy.value = true
  try {
    const updated = await updateStudentProfile(value)
    syncProfile(updated)
    updateDoctorInfo({ name: updated.displayName })
    emit('updated', updated)
    notice.value = '已保存，排行榜将显示新的展示名。'
  } catch (cause) {
    error.value = (cause as Error).message || '保存失败，请稍后重试。'
  } finally {
    busy.value = false
  }
}

onMounted(() => {
  if (!usesExternalProfile.value) void load()
})

defineExpose({ load })
</script>

<style scoped>
.student-id { overflow: hidden; }
.section-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding: 16px 18px 12px; border-bottom: 1px solid var(--border); }
.section-heading > span { color: var(--muted); font-size: 11px; }
.section-heading h2 { margin-top: 6px; font: 700 15px/1.2 var(--font-display); }
.eyebrow { color: var(--muted); font: 600 10px/1.2 var(--font-mono); letter-spacing: .08em; }
.body { display: grid; gap: 8px; padding: 14px 18px 16px; }
.current { margin: 0 0 4px; font-size: 13px; }
.current b { font-weight: 500; }
.mono { font-family: var(--font-mono); }
label { color: var(--muted); font-size: 12px; }
.row { display: flex; gap: 8px; }
input { min-width: 0; flex: 1; height: 36px; border: 1px solid var(--border); border-radius: 7px; background: var(--surface); padding: 0 10px; color: var(--fg); font: inherit; }
input[aria-invalid='true'] { border-color: var(--danger); }
input:focus-visible, .save:focus-visible { outline: 2px solid var(--accent); outline-offset: 2px; }
.save { height: 36px; border: 0; border-radius: 7px; background: var(--accent); padding: 0 16px; color: #fff; font-size: 13px; cursor: pointer; }
.save:disabled { cursor: not-allowed; opacity: .55; }
.hint { margin: 0; color: var(--muted); font-size: 11px; line-height: 1.5; }
.status { min-height: 18px; margin: 0; color: var(--success); font-size: 12px; }
.status.bad { color: var(--danger); }
@media (max-width: 480px) {
  .section-heading { display: block; }
  .section-heading > span { display: block; margin-top: 7px; }
  .row { align-items: stretch; flex-direction: column; }
  .save { width: 100%; }
}
</style>
