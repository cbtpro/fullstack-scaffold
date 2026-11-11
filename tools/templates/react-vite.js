import { defineConfig } from 'vite';
import framework from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [framework()],
  server: {
    proxy: {
      '/api': { target: process.env.API_TARGET || 'http://127.0.0.1:8080', changeOrigin: true },
    },
  },
});
