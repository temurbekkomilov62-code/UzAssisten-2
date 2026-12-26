import { defineConfig, type Plugin } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

function inlineBuildAssets(): Plugin {
  return {
    name: 'inline-build-assets',
    enforce: 'post',
    apply: 'build',
    generateBundle(_opts, bundle) {
      const htmlAsset = bundle['index.html'];
      if (!htmlAsset || htmlAsset.type !== 'asset') return;
      let html = String(htmlAsset.source);
      for (const [fileName, chunk] of Object.entries(bundle)) {
        if (chunk.type === 'chunk' && chunk.isEntry) {
          const escaped = fileName.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
          const re = new RegExp(`<script[^>]*src=["']/?${escaped}["'][^>]*>\\s*</script>`, 'i');
          const safeCode = chunk.code.replace(/<\/script/gi, '<\\/script');
          html = html.replace(re, () => `<script type="module">${safeCode}</script>`);
          delete bundle[fileName];
        } else if (chunk.type === 'asset' && fileName.endsWith('.css')) {
          const escaped = fileName.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
          const re = new RegExp(`<link[^>]*href=["']/?${escaped}["'][^>]*>`, 'i');
          const safeCss = String(chunk.source).replace(/<\/style/gi, '<\\/style');
          html = html.replace(re, () => `<style>${safeCss}</style>`);
          delete bundle[fileName];
        }
      }
      htmlAsset.source = html;
    },
  };
}

export default defineConfig({
  plugins: [react(), tailwindcss(), inlineBuildAssets()],
  server: {
    port: 3000,
    host: '0.0.0.0',
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    cssCodeSplit: false,
  },
});
