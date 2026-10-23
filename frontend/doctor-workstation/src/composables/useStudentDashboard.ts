import { computed, ref } from 'vue'
import {
  fetchLeaderboard,
  fetchStudentProfile,
  fetchStudyReport,
  listTrainingCases,
} from '@/composables/useTraining'
import { trainingCaseRoute } from '@/types/training'
import type {
  Leaderboard,
  StudentProfile,
  TrainingCaseSummary,
  TrainingRecommend,
  TrainingStudyReport,
} from '@/types/training'

export type StudentDashboardModule = 'profile' | 'cases' | 'leaderboard' | 'report'

export interface StudentContinueCase {
  id: number
  title: string
  caseType: TrainingCaseSummary['caseType']
  difficulty: number | null
  mode: 'continue' | 'recommended'
}

function errorMessage(error: unknown) {
  return error instanceof Error && error.message ? error.message : '数据加载失败，请稍后重试。'
}

function averageRate(cases: TrainingCaseSummary[]) {
  const submitted = cases.filter((item) => item.attemptStatus === 'SUBMITTED' && item.scoreRate != null)
  if (!submitted.length) return null
  return submitted.reduce((sum, item) => sum + (item.scoreRate || 0), 0) / submitted.length
}

function toContinueCase(item: TrainingCaseSummary | TrainingRecommend, mode: StudentContinueCase['mode']): StudentContinueCase {
  return {
    id: item.id,
    title: item.title,
    caseType: item.caseType,
    difficulty: item.difficulty,
    mode,
  }
}

export function useStudentDashboard() {
  const profile = ref<StudentProfile | null>(null)
  const cases = ref<TrainingCaseSummary[]>([])
  const leaderboard = ref<Leaderboard | null>(null)
  const report = ref<TrainingStudyReport | null>(null)
  const loading = ref(false)
  const errors = ref<Partial<Record<StudentDashboardModule, string>>>({})

  const inProgressCase = computed(() => cases.value.find((item) => item.attemptStatus === 'IN_PROGRESS') || null)
  const completedCases = computed(() => cases.value
    .filter((item) => item.attemptStatus === 'SUBMITTED')
    .sort((a, b) => (b.submittedAt || '').localeCompare(a.submittedAt || '')))
  const continueCase = computed<StudentContinueCase | null>(() => {
    if (inProgressCase.value) return toContinueCase(inProgressCase.value, 'continue')
    const recommendation = report.value?.recommendations?.[0]
    return recommendation ? toContinueCase(recommendation, 'recommended') : null
  })
  const completedCount = computed(() => report.value?.stats.submitted ?? completedCases.value.length)
  const avgRate = computed(() => report.value?.stats.avgRate ?? averageRate(cases.value))
  const points = computed(() => leaderboard.value?.me.points ?? completedCases.value.reduce((sum, item) => sum + (item.points || 0), 0))
  const rank = computed(() => leaderboard.value?.me.rank ?? null)
  const inProgressCount = computed(() => cases.value.filter((item) => item.attemptStatus === 'IN_PROGRESS').length)
  const publishedCount = computed(() => cases.value.length)

  async function load() {
    loading.value = true
    errors.value = {}
    const results = await Promise.allSettled([
      fetchStudentProfile(),
      listTrainingCases(),
      fetchLeaderboard(),
      fetchStudyReport(),
    ])

    const [profileResult, casesResult, leaderboardResult, reportResult] = results
    if (profileResult.status === 'fulfilled') profile.value = profileResult.value
    else errors.value.profile = errorMessage(profileResult.reason)
    if (casesResult.status === 'fulfilled') cases.value = casesResult.value
    else errors.value.cases = errorMessage(casesResult.reason)
    if (leaderboardResult.status === 'fulfilled') leaderboard.value = leaderboardResult.value
    else errors.value.leaderboard = errorMessage(leaderboardResult.reason)
    if (reportResult.status === 'fulfilled') report.value = reportResult.value
    else errors.value.report = errorMessage(reportResult.reason)

    loading.value = false
  }

  function routeFor(item: StudentContinueCase) {
    return trainingCaseRoute(item)
  }

  return {
    profile,
    cases,
    leaderboard,
    report,
    loading,
    errors,
    inProgressCase,
    completedCases,
    continueCase,
    completedCount,
    avgRate,
    points,
    rank,
    inProgressCount,
    publishedCount,
    routeFor,
    load,
  }
}
