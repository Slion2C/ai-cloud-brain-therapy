import { vi } from 'vitest'

// Node 26 exposes an experimental storage global that returns undefined unless
// --localstorage-file is set, shadowing happy-dom's Storage. Install a small
// in-memory Storage-compatible polyfill when the environment global is absent.
function createMemoryStorage() {
  const store = new Map<string, string>()
  return {
    get length() {
      return store.size
    },
    clear: () => store.clear(),
    getItem: (key: string) => (store.has(String(key)) ? store.get(String(key))! : null),
    key: (index: number) => Array.from(store.keys())[index] ?? null,
    removeItem: (key: string) => { store.delete(String(key)) },
    setItem: (key: string, value: string) => { store.set(String(key), String(value)) },
  }
}

for (const key of ['localStorage', 'sessionStorage'] as const) {
  if (!globalThis[key]) {
    Object.defineProperty(globalThis, key, {
      value: createMemoryStorage(),
      configurable: true,
      writable: true,
    })
  }
}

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
