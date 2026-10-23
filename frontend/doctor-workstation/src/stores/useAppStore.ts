import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { clearDoctorSession } from '@/api/client'
import type { DoctorInfo } from '@/types'

export const useAppStore = defineStore('app', () => {
  // ─── State ───
  const isLoggedIn = ref(false)
  const currentUser = ref<DoctorInfo | null>(null)
  const sidebarCollapsed = ref(false)
  const globalLoading = ref(false)

  // ─── Getters ───
  const userName = computed(() => currentUser.value?.name ?? '')
  const isAuthenticated = computed(() => isLoggedIn.value && currentUser.value !== null)

  // ─── Router (top-level, not inside an action) ───
  const router = useRouter()

  // ─── Actions ───
  function setUser(user: DoctorInfo | null) {
    currentUser.value = user
    isLoggedIn.value = user !== null
    if (user) {
      localStorage.setItem('doctorInfo', JSON.stringify(user))
    } else {
      localStorage.removeItem('doctorInfo')
    }
  }

  function toggleSidebar() {
    sidebarCollapsed.value = !sidebarCollapsed.value
  }

  function logout() {
    setUser(null)
    clearDoctorSession()
    localStorage.removeItem('doctorInfo')
    localStorage.removeItem('doctorRoleId')
    router.push('/login')
  }

  function hydrate() {
    const raw = localStorage.getItem('doctorInfo')
    if (raw) {
      try {
        const doctor = JSON.parse(raw) as DoctorInfo
        setUser(doctor)
      } catch {
        // ignore corrupt localStorage data
      }
    }
  }

  return {
    isLoggedIn,
    currentUser,
    sidebarCollapsed,
    globalLoading,
    userName,
    isAuthenticated,
    setUser,
    toggleSidebar,
    logout,
    hydrate,
  }
})
