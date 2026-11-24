import path from 'node:path'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig, loadEnv } from 'vite'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  return {
    plugins: [react(), tailwindcss()],
    resolve: {
      alias: {
        '@': path.resolve(import.meta.dirname, './src'),
      },
    },
    build: {
      // three.js 청크(약 540KB)는 메인 화면에서만 따로 내려받으므로 경고 기준을 그만큼 올린다
      chunkSizeWarningLimit: 600,
    },
    server: {
      proxy: {
        '/api': env.VITE_API_TARGET ?? 'http://localhost:8080',
      },
    },
  }
})
