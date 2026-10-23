import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { clearPatientSession } from '@/api/client'
import type { PatientInfo } from '@/types'

export const useAppStore = defineStore('app', () => {
  // ─── State ───
  const isLoggedIn = ref(false)
  const currentUser = ref<PatientInfo | null>(null)
  const sidebarCollapsed = ref(false)
  const globalLoading = ref(false)
  const unreadCount = ref(0)

  // ─── Getters ───
  const userName = computed(() => currentUser.value?.name ?? '')
  const isAuthenticated = computed(() => isLoggedIn.value && currentUser.value !== null)

  // ─── Router (top-level, not inside an action) ───
  const router = useRouter()

  // ─── Actions ───
  function setUser(user: PatientInfo | null) {
    currentUser.value = user
    isLoggedIn.value = user !== null
    if (user) {
      localStorage.setItem('patientInfo', JSON.stringify(user))
    } else {
      localStorage.removeItem('patientInfo')
    }
  }

  function toggleSidebar() {
    sidebarCollapsed.value = !sidebarCollapsed.value
  }

  function logout() {
    setUser(null)
    clearPatientSession()
    localStorage.removeItem('patientInfo')
    router.push('/login')
  }

  function hydrate() {
    const raw = localStorage.getItem('patientInfo')
    if (raw) {
      try {
        const patient = JSON.parse(raw) as PatientInfo
        setUser(patient)
      } catch {
        // ignore corrupt localStorage data
      }
    }
  }

  function setUnreadCount(count: number) {
    unreadCount.value = count
  }

  return {
    isLoggedIn,
    currentUser,
    sidebarCollapsed,
    globalLoading,
    unreadCount,
    userName,
    isAuthenticated,
    setUser,
    toggleSidebar,
    logout,
    hydrate,
    setUnreadCount,
  }
})
