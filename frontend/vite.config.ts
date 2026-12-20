import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// In development Vite passes these calls on to the backend. In the jar the backend serves the pages
// itself, so the addresses are the same in both cases and no CORS setup is needed.
const backend = process.env.REDTRACE_API ?? 'http://localhost:8080'

export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/analyses': backend,
      '/groups': backend,
    },
  },
})
