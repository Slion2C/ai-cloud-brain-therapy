import { vi } from 'vitest'

// Mock Pinia globally for all tests
vi.mock('pinia', () => {
  const ref = (val: any) => ({ value: val })
  const computed = (fn: () => any) => ({ value: fn() })
  return {
    defineStore: () => () => ({
      isLoggedIn: ref(false),
      currentUser: ref(null),
      sidebarCollapsed: ref(false),
      globalLoading: ref(false),
      unreadCount: ref(0),
      userName: computed(() => ''),
      isAuthenticated: computed(() => false),
      setUser: vi.fn(),
      toggleSidebar: vi.fn(),
      logout: vi.fn(),
      hydrate: vi.fn(),
      setUnreadCount: vi.fn(),
    }),
    storeToRefs: (store: any) => store,
    createPinia: vi.fn(() => ({ install: vi.fn() })),
    setActivePinia: vi.fn(),
  }
})
