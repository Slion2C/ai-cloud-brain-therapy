export type MockHandler<TBody = unknown, TResult = unknown> = (body: TBody) => TResult | Promise<TResult>

export interface MockRegistry<TResult = unknown> {
  register(key: string, handler: MockHandler<any, TResult>): void
  registerRoute(method: string, path: string, handler: MockHandler<any, TResult>): void
  unregister(key: string): void
  clear(): void
  find(method: string, path: string): MockHandler<any, TResult> | undefined
  keys(): string[]
}

interface RegisteredEntry<TResult> {
  pattern: string
  method: string
  path: string
  handler: MockHandler<any, TResult>
}

function splitPath(path: string): { pathname: string; query: URLSearchParams } {
  const [pathname, query = ''] = path.split('?', 2)
  return { pathname, query: new URLSearchParams(query) }
}

function matchPattern(pattern: string, pathname: string): boolean {
  if (pattern === pathname) return true
  if (pattern.endsWith('/*')) return pathname.startsWith(pattern.slice(0, -1))
  if (pattern.includes('{') && pattern.includes('}')) {
    const regex = new RegExp('^' + pattern.replace(/\{[\w-]+\}/g, '([^/]+)') + '$')
    return regex.test(pathname)
  }
  if (pattern.includes('*')) {
    const regex = new RegExp('^' + pattern.replace(/\*/g, '[^/]+').replace(/\//g, '\\/') + '$')
    return regex.test(pathname)
  }
  return false
}

export function createMockRegistry<TResult = unknown>(): MockRegistry<TResult> {
  const entries: RegisteredEntry<TResult>[] = []

  const upsert = (key: string, handler: MockHandler<any, TResult>) => {
    const parts = key.trim().split(/\s+/)
    const method = (parts.length > 1 ? parts[0] : 'GET').toUpperCase()
    const path = parts.length > 1 ? parts.slice(1).join(' ') : parts[0]
    const existing = entries.findIndex((entry) => entry.method === method && entry.path === path)
    const entry: RegisteredEntry<TResult> = { pattern: key, method, path, handler }
    if (existing >= 0) entries[existing] = entry
    else entries.push(entry)
  }

  return {
    register(key, handler) {
      upsert(key, handler)
    },
    registerRoute(method, path, handler) {
      upsert(`${method.toUpperCase()} ${path}`, handler)
    },
    unregister(key) {
      const index = entries.findIndex((entry) => entry.pattern === key)
      if (index >= 0) entries.splice(index, 1)
    },
    clear() {
      entries.length = 0
    },
    keys() {
      return entries.map((entry) => entry.pattern)
    },
    find(method, path) {
      const normalizedMethod = method.toUpperCase()
      const { pathname } = splitPath(path)
      const exact = entries.find((entry) => (entry.method === normalizedMethod || entry.method === '*') && entry.path === pathname)
      if (exact) return exact.handler
      let best: RegisteredEntry<TResult> | undefined
      let bestScore = -1
      for (const entry of entries) {
        if (entry.method !== normalizedMethod && entry.method !== '*') continue
        if (!matchPattern(entry.path, pathname)) continue
        const score = entry.path.replace(/[*{}]/g, '').length
        if (score > bestScore) {
          best = entry
          bestScore = score
        }
      }
      return best?.handler
    },
  }
}
