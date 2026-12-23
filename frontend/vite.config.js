import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue()],
  // same address for the site, the API and the sockets, like nginx.conf in production
  server: {
    proxy: {
      '/api': 'http://localhost:8081',
      '/socket.io': { target: 'http://localhost:9092', ws: true },
    },
  },
})
