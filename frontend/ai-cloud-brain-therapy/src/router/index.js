import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  // Auth
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/auth/LoginView.vue'),
    meta: { layout: 'blank' }
  },
  {
    path: '/register',
    name: 'Register',
    component: () => import('@/views/auth/RegisterView.vue'),
    meta: { layout: 'blank' }
  },
  // Home
  {
    path: '/',
    name: 'Home',
    component: () => import('@/views/home/HomeView.vue'),
    meta: { navId: 'home', title: '首页' }
  },
  // Triage
  {
    path: '/triage',
    name: 'Triage',
    component: () => import('@/views/triage/TriageView.vue'),
    meta: { navId: 'triage', title: '智能分诊' }
  },
  {
    path: '/triage/result',
    name: 'TriageResult',
    component: () => import('@/views/triage/TriageResultView.vue'),
    meta: { navId: 'triage', title: '分诊结果' }
  },
  // Registration
  {
    path: '/registration',
    name: 'Registration',
    component: () => import('@/views/registration/RegistrationView.vue'),
    meta: { navId: 'registration', title: '在线挂号' }
  },
  {
    path: '/registration/select-doctor',
    redirect: '/registration'
  },
  {
    path: '/registration/detail',
    name: 'RegistrationDetail',
    component: () => import('@/views/registration/RegistrationDetailView.vue'),
    meta: { navId: 'registration', title: '挂号详情' }
  },
  // Records
  {
    path: '/records',
    name: 'Records',
    component: () => import('@/views/records/RecordsView.vue'),
    meta: { navId: 'records', title: '挂号记录' }
  },
  {
    path: '/records/medical',
    name: 'MedicalRecords',
    component: () => import('@/views/records/MedicalRecordsView.vue'),
    meta: { navId: 'records', title: '电子病历' }
  },
  {
    path: '/records/prescriptions',
    name: 'Prescriptions',
    component: () => import('@/views/records/PrescriptionsView.vue'),
    meta: { navId: 'records', title: '处方记录' }
  },
  {
    path: '/records/test-results',
    name: 'TestResults',
    component: () => import('@/views/records/TestResultsView.vue'),
    meta: { navId: 'records', title: '检查结果' }
  },
  // Recommendations (under records section)
  {
    path: '/records/recommendations',
    name: 'Recommendations',
    component: () => import('@/views/records/RecommendationsView.vue'),
    meta: { navId: 'records', title: '生活与饮食推荐' }
  },
  // Profile
  {
    path: '/profile',
    name: 'Profile',
    component: () => import('@/views/profile/ProfileView.vue'),
    meta: { navId: 'profile', title: '个人中心' }
  },
  {
    path: '/profile/health-trends',
    name: 'HealthTrends',
    component: () => import('@/views/profile/HealthTrendsView.vue'),
    meta: { navId: 'profile', title: '健康趋势' }
  },
  {
    path: '/profile/lifestyle',
    name: 'Lifestyle',
    component: () => import('@/views/profile/LifestyleView.vue'),
    meta: { navId: 'profile', title: '生活方式' }
  },
  // 404
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/NotFoundView.vue')
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior() {
    return { top: 0 }
  }
})

export default router
