import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// In development the browser calls /api/... on the Vite server, and Vite passes the call on to the
// backend without the /api part. So the backend needs no CORS setup.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api': {
        target: process.env.REDTRACE_API ?? 'http://localhost:8080',
        rewrite: (path) => path.replace(/^\/api/, ''),
      },
    },
  },
})
