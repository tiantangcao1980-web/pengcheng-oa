import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { resolve } from 'path'

export default defineConfig({
  plugins: [vue()],
  base: '/',
  resolve: {
    alias: {
      '@': resolve(__dirname, 'src')
    }
  },
  build: {
    outDir: resolve(__dirname, '../pengcheng-starter/src/main/resources/static'),
    emptyOutDir: true,
    // 适当抬高，避免 echarts/xterm 单 chunk 即超过 500KB 警告
    chunkSizeWarningLimit: 1500,
    rollupOptions: {
      output: {
        // 把巨型依赖拆成独立 chunk，提升首屏 + 缓存命中
        manualChunks(id: string) {
          if (id.includes('node_modules')) {
            if (id.includes('naive-ui') || id.includes('vueuc') || id.includes('@css-render')) {
              return 'vendor-naive'
            }
            if (id.includes('echarts') || id.includes('zrender')) {
              return 'vendor-echarts'
            }
            if (id.includes('@xterm') || id.includes('xterm')) {
              return 'vendor-xterm'
            }
            if (id.includes('@tiptap')) {
              return 'vendor-editor'
            }
            if (id.includes('marked')) {
              return 'vendor-markdown'
            }
            if (id.includes('vue') || id.includes('pinia') || id.includes('@vue')) {
              return 'vendor-vue'
            }
            return 'vendor'
          }
        }
      }
    }
  },
  server: {
    port: 3001,
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true
      },
      '/ws': {
        target: 'ws://localhost:8080',
        ws: true,
        changeOrigin: true
      }
    }
  }
})
