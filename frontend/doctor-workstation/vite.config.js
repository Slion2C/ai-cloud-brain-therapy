import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'
import https from 'node:https'

// DashScope 的阿里 ALB 拒绝 Node 默认的 TLS 1.3 + ALPN 握手（返回 RST）
// 强制 TLS 1.2 + 不协商 ALPN，绕开 ALB 兼容问题
const dashscopeAgent = new https.Agent({
  minVersion: 'TLSv1.2',
  maxVersion: 'TLSv1.2',
  ALPNProtocols: ['http/1.1'],
})

export default defineConfig(({ command }) => ({
  plugins: [vue()],
  base: '/doctor/',
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    host: '0.0.0.0',
    port: 5174,
    strictPort: true,
    open: true,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: false,
      },
      '/asr-proxy': {
        target: 'wss://dashscope.aliyuncs.com',
        ws: true,
        changeOrigin: true,
        agent: dashscopeAgent,
        rewrite: (path) => path.replace(/^\/asr-proxy/, ''),
        configure: (proxy) => {
          // 浏览器 WebSocket 无法自定义 Header，前端把 token 放在 URL query
          // 这里在代理层把 token 转成 Authorization Bearer 头
          proxy.on('proxyReqWs', (proxyReq, req) => {
            const rawUrl = req.url || ''
            const qIndex = rawUrl.indexOf('?')
            if (qIndex === -1) return
            const params = new URLSearchParams(rawUrl.slice(qIndex + 1))
            const token = params.get('token')
            if (token) {
              proxyReq.setHeader('Authorization', 'Bearer ' + token)
              params.delete('token')
              const newQuery = params.toString()
              proxyReq.path = rawUrl.slice(0, qIndex) + (newQuery ? '?' + newQuery : '')
            }
            // DashScope 对 Origin 敏感，去掉浏览器带过来的 http://localhost:5174
            proxyReq.removeHeader('origin')
          })
        },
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
}))
