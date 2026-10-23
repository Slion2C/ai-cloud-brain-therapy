import 'vue-router'

declare module 'vue-router' {
  interface RouteMeta {
    layout?: 'blank'
    navId?: string
    title?: string
    requiresAuth?: boolean
  }
}
