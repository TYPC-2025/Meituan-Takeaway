import { defineConfig } from 'vite';
export default defineConfig({
  base: '/merchant/',
  build: { outDir: '../backend/src/main/resources/static/merchant', emptyOutDir: true, rollupOptions: { input: { main: "index.html", delivery: "delivery.html", support: "support.html" } } },
  resolve: { alias: { vue: 'vue/dist/vue.esm-bundler.js' } }
});
