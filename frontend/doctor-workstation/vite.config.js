import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    port: 5174,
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
        rewrite: (path) => path.replace(/^\/asr-proxy/, ''),
        configure: (proxy) => {
          proxy.on('proxyReqWs', (proxyReq, req) => {
            // 从查询参数中读取 token，设为 Authorization 请求头
            const parsed = new URL(req.url || '', 'http://localhost')
            const token = parsed.searchParams.get('token')
            if (token) {
              proxyReq.setHeader('Authorization', `Bearer ${token}`)
            }
          })
        }
      }
    },
  },
  build: {
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (id.includes('node_modules/element-plus')) return 'vendor-ep'
          if (id.includes('node_modules/vue')) return 'vendor-vue'
        }
      }
    }
  }
})
