import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  return {
    plugins: [vue()],
    // The patient SPA is published below /patient/ in the shared admin-web
    // image. Keep the standalone dev server at the origin root, while making
    // a plain production build safe to deploy without an extra env file.
    base: env.VITE_APP_BASE || (mode === 'production' ? '/patient/' : '/'),
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url))
      }
    },
    server: {
      host: '127.0.0.1',
      port: 5173,
      strictPort: true,
      open: true,
      hmr: {
        host: '127.0.0.1',
        port: 5173,
      },
      proxy: {
        '/api': {
          target: 'http://localhost:8080',
          changeOrigin: true,
        },
        // 通知 WebSocket（STOMP）走网关
        '/ws': {
          target: 'ws://localhost:8080',
          ws: true,
          changeOrigin: true,
        },
      },
    },
    test: {
      environment: 'happy-dom',
      globals: true,
      setupFiles: ['src/__tests__/setup/vitest.ts'],
      include: ['src/**/*.{test,spec}.{ts,js}'],
      coverage: {
        provider: 'v8',
        reporter: ['text', 'html', 'lcov'],
        include: ['src/**/*.{ts,vue}'],
        exclude: ['src/**/*.d.ts', 'src/**/*.test.ts', 'src/main.ts', 'src/env.d.ts']
      }
    }
  }
})
