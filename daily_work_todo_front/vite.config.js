import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import vueDevTools from 'vite-plugin-vue-devtools'

// https://vite.dev/config/
export default defineConfig({
  plugins: [
    vue(),
    vueDevTools(),
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  // 构建产物直接输出到后端的 classpath:/static，
  // 这样 `mvnw clean package` 会自动把前端资源打进 jar，前后端合体。
  build: {
    outDir: '../src/main/resources/static',
    emptyOutDir: true,
  },
  server: {
    proxy: {
      '/api': {
        target: 'http://localhost:38080',
        changeOrigin: true,
        // 后端已由 WebMvcConfig 统一追加 /api 前缀，不再 rewrite 去前缀
      },
    },
  },
})
