import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.js',
    // The tests set these, so they never call a real service.
    env: {
      VITE_AUTH_URL: 'http://auth.test',
      VITE_VOTING_URL: 'http://voting.test',
    },
  },
})
