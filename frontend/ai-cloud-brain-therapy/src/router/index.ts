import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import { getPatientToken } from '@/api/client'
import { patientProfileCompletionRequired, safePatientRedirect } from '@/utils/patientNavigation'

import '@/types/router'

const routes: RouteRecordRaw[] = [
  { path: '/login', name: 'Login', component: () => import('@/views/auth/LoginView.vue'), meta: { layout: 'blank' } },
  { path: '/register', name: 'Register', component: () => import('@/views/auth/RegisterView.vue'), meta: { layout: 'blank' } },
  { path: '/privacy', name: 'PrivacyPolicy', component: () => import('@/views/auth/PrivacyPolicyView.vue'), meta: { layout: 'blank', title: '隐私与敏感个人信息处理说明' } },
  { path: '/', name: 'Home', component: () => import('@/views/home/HomeView.vue'), meta: { navId: 'home', title: '就诊首页' } },
  { path: '/triage', name: 'Triage', component: () => import('@/views/triage/TriageView.vue'), meta: { navId: 'triage', title: '智能分诊' } },
  { path: '/triage/result', name: 'TriageResult', component: () => import('@/views/triage/TriageResultView.vue'), meta: { navId: 'triage', title: '分诊结果' } },
  { path: '/registration', name: 'Registration', component: () => import('@/views/registration/RegistrationView.vue'), meta: { navId: 'registration', title: '预约挂号' } },
  { path: '/registration/select-doctor', redirect: '/registration' },
  { path: '/registration/create', redirect: '/registration' },
  { path: '/registration/detail', name: 'RegistrationDetail', component: () => import('@/views/registration/RegistrationDetailView.vue'), meta: { navId: 'records', title: '预约详情' } },
  { path: '/records', name: 'Records', component: () => import('@/views/records/RecordsView.vue'), meta: { navId: 'records', title: '挂号记录' } },
  { path: '/records/medical', name: 'MedicalRecords', component: () => import('@/views/records/MedicalRecordsView.vue'), meta: { navId: 'records', title: '电子病历' } },
  { path: '/records/prescriptions', name: 'Prescriptions', component: () => import('@/views/records/PrescriptionsView.vue'), meta: { navId: 'records', title: '处方记录' } },
  { path: '/records/test-results', name: 'TestResults', component: () => import('@/views/records/TestResultsView.vue'), meta: { navId: 'records', title: '检查结果' } },
  { path: '/profile', name: 'Profile', component: () => import('@/views/profile/ProfileView.vue'), meta: { navId: 'profile', title: '个人资料' } },
  { path: '/profile/account-security', name: 'AccountSecurity', component: () => import('@/views/profile/AccountSecurityView.vue'), meta: { navId: 'profile', title: '账号与安全' } },
  { path: '/profile/training-consents', name: 'TrainingConsents', component: () => import('@/views/profile/TrainingConsentView.vue'), meta: { navId: 'profile', title: '教学案例使用申请' } },
  { path: '/profile/health-trends', name: 'HealthTrends', component: () => import('@/views/profile/HealthTrendsView.vue'), meta: { navId: 'health', title: '健康趋势' } },
  { path: '/profile/lifestyle', name: 'Lifestyle', component: () => import('@/views/profile/LifestyleView.vue'), meta: { navId: 'health', title: '健康建议' } },
  { path: '/profile/companion', name: 'Companion', component: () => import('@/views/profile/CompanionView.vue'), meta: { navId: 'companion', title: '健康副驾' } },
  { path: '/:pathMatch(.*)*', name: 'NotFound', component: () => import('@/views/NotFoundView.vue') },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
  scrollBehavior() { return { top: 0 } },
})

router.beforeEach((to) => {
  // 登录/注册页（blank 布局）始终放行
  if (to.meta?.layout === 'blank') return true
  // 无 token 时跳转登录
  if (!getPatientToken()) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (patientProfileCompletionRequired() && to.name !== 'Profile') {
    return { path: '/profile', query: { onboarding: '1', redirect: safePatientRedirect(to.fullPath) } }
  }
  return true
})

export default router
