import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

const repositoryRoot = fileURLToPath(new URL('../', import.meta.url))

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, repositoryRoot, ['VITE_', 'JAVA_PORT'])
  return {
    envDir: repositoryRoot,
    envPrefix: 'VITE_',
    define: {
      'import.meta.env.VITE_APP_DEMO_MODE': JSON.stringify(mode === 'demo' ? 'true'
        : mode === 'connected' ? 'false' : env.VITE_APP_DEMO_MODE || (mode === 'development' ? 'true' : 'false')),
      'import.meta.env.VITE_APP_BASE_API': JSON.stringify(mode === 'production'
        ? env.VITE_APP_PRODUCTION_BASE_API || '/prod-api' : env.VITE_APP_BASE_API || '/dev-api'),
    },
    plugins: [vue()],
    // Preserve the shared RuoYi API imports and local backend proxy.
    resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
    server: {
      proxy: {
        '/dev-api': {
          target: env.VITE_BACKEND_TARGET || `http://127.0.0.1:${env.JAVA_PORT || '8081'}`,
          changeOrigin: true,
          rewrite: path => path.replace(/^\/dev-api/, ''),
        },
      },
    },
    css: {
      postcss: {
        plugins: [{
          postcssPlugin: 'simrecrut-font-family',
          Declaration: {
            // Element Plus includes a localized font name in its default CSS.
            '--el-font-family': (declaration) => {
              declaration.value = '"Segoe UI", Arial, sans-serif'
            },
          },
        }],
      },
    },
  }
})
