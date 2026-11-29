import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// In dev, /api calls go to the Java backend (default port 8080).
const backend = process.env.CODEREV_API || 'http://localhost:8080';

export default defineConfig({
  plugins: [react()],
  server: { port: 5173, proxy: { '/api': backend } },
});
