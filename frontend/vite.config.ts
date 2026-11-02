/** Configuração do Vite para desenvolvimento, React e build de produção. */
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  build: {
    rollupOptions: {
      input: {
        app: 'index.html',
      },
    },
  },
  server: {
    proxy: {
      // A rota mais específica encaminha dashboards pelo BFF independente.
      '/api/bff': {
        target: 'http://localhost:3001',
        changeOrigin: true,
      },
      // Requisições /api que não pertencem ao BFF seguem para o backend local.
      '/api': { 
        target: 'http://localhost:8081',
        changeOrigin: true,
      },
    },
  },
});
