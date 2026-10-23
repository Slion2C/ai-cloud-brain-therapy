import 'vue-router'
import type { RoleId } from '@/types'

declare module 'vue-router' {
  interface RouteMeta {
    layout?: 'blank'
    navId?: string
    title?: string
    roles?: RoleId[]
  }
}
