import { onBeforeUnmount, onMounted, ref, type Ref } from 'vue'
import { onBeforeRouteLeave, useRoute } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { reportTrainingEvent } from '@/composables/useTraining'
import { attemptStarted } from '@/types/training'
import type { LabJudge, TrainingAttemptStatus } from '@/types/training'

/** One wording for every submit in the student pages. */
export const SUBMIT_CONFIRM = '提交后不能再修改，并会显示教师答案。确定提交吗？'
/** One wording for leaving a student page with unsaved input. */
export const LEAVE_CONFIRM = '有未保存的作答，离开后会丢失。确定离开吗？'

/**
 * Answers are saved by hand, so leaving with unsaved input asks first: an in-app link gets a dialog,
 * a refresh or closing the tab gets the browser's own prompt. Call it from setup of a routed page.
 */
export function guardUnsaved(isDirty: () => boolean) {
  const onBeforeUnload = (e: BeforeUnloadEvent) => {
    if (!isDirty()) return
    e.preventDefault()
    e.returnValue = ''
  }
  onMounted(() => window.addEventListener('beforeunload', onBeforeUnload))
  onBeforeUnmount(() => window.removeEventListener('beforeunload', onBeforeUnload))

  // A second navigation while the dialog is open (e.g. the back button) waits for the same answer.
  let asking: Promise<boolean> | null = null
  onBeforeRouteLeave(() => {
    if (!isDirty()) return true
    asking ??= ElMessageBox.confirm(LEAVE_CONFIRM, '离开作答页', { confirmButtonText: '离开', cancelButtonText: '留下继续作答', type: 'warning' })
      .then(() => true, () => false).finally(() => { asking = null })
    return asking
  })
}

/** Lab judgements compared by value; the order does not matter. */
export function sameLabs(a: LabJudge[], b: LabJudge[]) {
  const key = (ls: LabJudge[]) => [...ls].sort((x, y) => x.index - y.index).map(l => `${l.index}:${l.flag}`).join()
  return key(a) === key(b)
}

interface CaseLike { attemptStatus: TrainingAttemptStatus; previewedRefs: string[] }

/**
 * Loading, starting, busy/error handling and preview bookkeeping shared by the three student case pages.
 * onApply runs after every server response lands in data (focus is true for load and start).
 */
export function useTrainingCase<T extends CaseLike>(opts: {
  fetch: (id: number) => Promise<T>
  start: (id: number) => Promise<T>
  onApply?: (next: T, prev: T | undefined, focus: boolean) => void
}) {
  const route = useRoute()
  const caseId = Number(route.params.id)
  const data = ref<T>() as Ref<T | undefined>
  const loading = ref(false), busy = ref(false), error = ref('')

  function apply(next: T, focus = false) {
    const prev = data.value
    data.value = next
    opts.onApply?.(next, prev, focus)
  }

  async function run(task: () => Promise<void>) {
    busy.value = true; error.value = ''
    try { await task(); return true } catch (e) { error.value = (e as Error).message; return false } finally { busy.value = false }
  }

  async function load() {
    loading.value = true; error.value = ''
    try {
      apply(await opts.fetch(caseId), true)
      if (data.value && attemptStarted(data.value.attemptStatus)) void reportTrainingEvent(caseId, 'CASE_OPENED')
    } catch (e) { error.value = (e as Error).message } finally { loading.value = false }
  }

  function start() {
    return run(async () => { apply(await opts.start(caseId), true); void reportTrainingEvent(caseId, 'CASE_OPENED') })
  }

  // The server wrote SOURCE_PREVIEWED; mirror it locally so the answer area unlocks without a refetch.
  function markPreviewed(ref: string) {
    error.value = ''
    if (data.value && !data.value.previewedRefs.includes(ref)) data.value.previewedRefs = [...data.value.previewedRefs, ref]
  }

  /** Resolves false when the student chose to keep checking. */
  async function confirmSubmit(title: string) {
    try {
      await ElMessageBox.confirm(SUBMIT_CONFIRM, title, { confirmButtonText: '提交', cancelButtonText: '再检查一下', type: 'warning' })
      return true
    } catch { return false }
  }

  return { caseId, data, loading, busy, error, apply, run, load, start, markPreviewed, confirmSubmit }
}

/** True below the given width; jsdom has no matchMedia, which counts as wide. */
export function useNarrow(maxWidth = 640) {
  const mq = typeof window !== 'undefined' && window.matchMedia ? window.matchMedia(`(max-width: ${maxWidth}px)`) : null
  const narrow = ref(!!mq?.matches)
  const onChange = (e: MediaQueryListEvent) => { narrow.value = e.matches }
  mq?.addEventListener?.('change', onChange)
  onBeforeUnmount(() => mq?.removeEventListener?.('change', onChange))
  return narrow
}
