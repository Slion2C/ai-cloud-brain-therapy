/// <reference types="vite/client" />

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<{}, {}, any>
  export default component
}

// Vite 环境变量类型声明
interface ImportMetaEnv {
  /** 是否使用 Mock 数据，true=Mock，false=真实API */
  readonly VITE_USE_MOCK: string
  /** 后端 API 基础地址 */
  readonly VITE_API_BASE_URL: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

declare module '@cloud-brain/tokens'
declare module '@cloud-brain/tokens/element-overrides.scss'
declare module '@cloud-brain/tokens/themes/patient.css'
