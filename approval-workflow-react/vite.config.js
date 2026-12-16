import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

// ★ The Stage 5 Spring Boot backend is HOSTED ON RENDER. Its URL lives in the .env file:
//     API_TARGET=https://approval-workflow-app.onrender.com
//   No mvn spring-boot:run, no MongoDB on your laptop.
// The browser talks only to Vite (http://localhost:5173). Vite forwards every /api call
// to Render, so page and API share ONE origin: the HttpOnly accessToken cookie and the
// XSRF-TOKEN cookie are first-party cookies and no CORS configuration is needed.
export default defineConfig(({ mode }) => {
  // vite.config.js runs in Node, where .env is NOT loaded automatically - loadEnv reads it.
  // Prefix '' = read every variable (not only VITE_*). A variable set in the terminal wins:
  //   API_TARGET=http://localhost:8080 npm run dev
  const env = loadEnv(mode, process.cwd(), '');
  const API_TARGET = env.API_TARGET || 'https://approval-workflow-app.onrender.com';

  const apiProxy = {
    '/api': {
      target: API_TARGET,
      changeOrigin: true,       // Host header = the Render host (Render routes by host name)
      secure: true,             // Render serves HTTPS with a valid certificate
      cookieDomainRewrite: '',  // store the cookies for localhost, not for onrender.com
      // The browser sends Origin: http://localhost:5173. Through the proxy the call is
      // same-origin, so drop the header - otherwise Spring's CORS check answers 403.
      configure: (proxy) => {
        proxy.on('proxyReq', (proxyReq) => proxyReq.removeHeader('origin'));
      },
    },
  };

  return {
    plugins: [react()],
    server: {
      port: 5173,
      proxy: apiProxy,
    },
    preview: {
      proxy: apiProxy,
    },
  };
});
