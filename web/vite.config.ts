import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 3001,
    // The browser only talks to port 3001, so the backend needs no CORS setup.
    proxy: {
      '/api': {
        target: 'http://localhost:8082',
        rewrite: (path) => path.replace(/^\/api/, ''),
      },
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: 'src/test/setup.ts',
    testTimeout: 30_000,
  },
})
