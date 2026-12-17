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
