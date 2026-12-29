import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue()],
  build: {
    // fonts stay files, never "data:" addresses: a strict Content-Security-Policy can then use font-src 'self' (TB-28)
    assetsInlineLimit: (file) => (file.endsWith('.woff2') ? false : undefined),
  },
  // same address for the site, the API and the sockets, like nginx.conf in production
  server: {
    proxy: {
      '/api': 'http://localhost:8081',
      '/socket.io': { target: 'http://localhost:9092', ws: true },
    },
  },
})
