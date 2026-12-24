import vue from '@vitejs/plugin-vue';
import { defineConfig } from 'vite';

export default defineConfig({
  plugins: [vue()],
  // 库模式使用相对资源路径，保证 worker 资源随 npm 包发布后可按 import.meta.url 定位
  base: './',
  worker: {
    format: 'es',
  },
  build: {
    lib: {
      entry: {
        index: 'src/index.ts',
        'admin-pages': 'src/admin-pages.ts',
      },
      formats: ['es'],
      cssFileName: 'style',
    },
    rollupOptions: {
      external: [
        '@element-plus/icons-vue',
        '@mango/admin-extension/core',
        '@mango/api-schema',
        '@mango/common',
        '@mango/common/utils/request',
        'element-plus',
        'pdfjs-dist',
        'vue',
      ],
      output: {
        entryFileNames: '[name].js',
      },
    },
  },
});
