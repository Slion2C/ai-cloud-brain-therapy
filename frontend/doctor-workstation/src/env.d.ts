/// <reference types="vite/client" />

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<{}, {}, any>
  export default component
}

declare module '@cloud-brain/tokens'
declare module '@cloud-brain/tokens/element-overrides.scss'
declare module '@cloud-brain/tokens/themes/doctor.css'
