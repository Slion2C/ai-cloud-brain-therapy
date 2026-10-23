import { defineStore } from 'pinia'
import { ref } from 'vue'

export const useAppStore = defineStore('app', () => {
  // ─── State ───
  const sidebarCollapsed = ref(false)
  const globalLoading = ref(false)

  // ─── Actions ───
  function toggleSidebar() {
    sidebarCollapsed.value = !sidebarCollapsed.value
  }

  function setGlobalLoading(loading: boolean) {
    globalLoading.value = loading
  }

  return {
    sidebarCollapsed,
    globalLoading,
    toggleSidebar,
    setGlobalLoading,
  }
})
