import react, { reactCompilerPreset } from '@vitejs/plugin-react'
import babel from '@rolldown/plugin-babel'
import { defineConfig, loadEnv } from 'vite'

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '')
  const gateway = 'http://localhost:8000'
  return {
    plugins: [react(), babel({ presets: [reactCompilerPreset()] })],
    server: {
      proxy: {
        '/api/auth': {
          target: env.API_PROXY_TARGET || env.AUTH_PROXY_TARGET || gateway,
          changeOrigin: true,
        },
        '/api/devices': {
          target: env.API_PROXY_TARGET || env.DEVICE_PROXY_TARGET || gateway,
          changeOrigin: true,
        },
        '/api/consumption': {
          target: env.API_PROXY_TARGET || env.MONITORING_PROXY_TARGET || gateway,
          changeOrigin: true,
        },
        '/api/users': {
          target: env.API_PROXY_TARGET || env.USER_PROXY_TARGET || gateway,
          changeOrigin: true,
        },
      },
    },
  }
})
