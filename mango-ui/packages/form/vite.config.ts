import vue from '@vitejs/plugin-vue';
import { defineConfig } from 'vite';

export default defineConfig({
  plugins: [vue()],
  build: {
    lib: {
      entry: 'src/index.ts',
      formats: ['es'],
      cssFileName: 'style',
      fileName: () => 'index.js',
    },
    rollupOptions: {
      external: ['@element-plus/icons-vue', 'element-plus', 'vue'],
    },
  },
});
