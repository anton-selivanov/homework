import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

// Where the dev proxy forwards /api and /uploads. Defaults to the local backend
// port; override with VITE_PROXY_TARGET (e.g. http://vm-host:3001) to point at a
// remote backend without editing this file.
const proxyTarget = process.env.VITE_PROXY_TARGET ?? 'http://localhost:3001';

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    host: true, // listen on all interfaces (0.0.0.0) so phones/devices on the LAN can reach the dev server
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': {
        target: proxyTarget,
        changeOrigin: true,
      },
      '/uploads': {
        target: proxyTarget,
        changeOrigin: true,
      },
    },
  },
  test: {
    environment: 'node',
    include: ['src/**/*.{test,spec}.{ts,tsx}'],
  },
  build: {
    rollupOptions: {
      output: {
        // Keep our own code in the index chunk and split third-party libraries
        // into vendor chunk(s): vendor code is far larger and changes far less
        // often than app code, so it caches independently. React core (react,
        // react-dom, scheduler) is bucketed separately so that no single chunk
        // exceeds Vite's 500 kB warning — Rollup may still consolidate the
        // vendor buckets, which is fine as long as each stays under that limit.
        manualChunks(id: string) {
          // Put ALL third-party code in ONE self-contained `vendor` chunk and the
          // app code in `index`. Do NOT split the dependencies into multiple
          // chunks: this app's libs (react, react-dom, scheduler, react-router,
          // react-markdown + the remark/rehype/unified tree) are mutually
          // interdependent, so splitting them (e.g. `react` in one chunk vs
          // `react-router` in another) creates a circular chunk dependency where
          // `React` is `undefined` at load time — "TypeError: undefined is not an
          // object (evaluating 'T.createContext')" — and <div id="root"> never
          // mounts. A single `vendor` chunk is self-contained (index imports
          // vendor, never the reverse), so no cycle can form. A >500 kB size
          // warning for that chunk is acceptable. (The Mermaid diagram renderer —
          // the one large optional dependency, lazy-imported by
          // `components/markdown/MermaidRenderer` — ships in this chunk too; it's
          // self-contained (no external diagram server) which suits a self-hosted
          // deployment. Carving it out would reintroduce a cross-chunk edge against
          // the single-vendor rule above, so it stays in `vendor`.)
          if (id.includes('node_modules')) return 'vendor';
          return undefined;
        },
      },
    },
  },
});
