import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
// Global styles (tokens + the `.ui-card` shell) must be imported BEFORE the
// app so they are emitted first in the bundle: component CSS modules then win
// the cascade when they override a shell property (e.g. `.card` padding).
import './index.css';
import App from './App';

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);

// Register the offline-capable service worker in production builds only —
// dev has its own asset pipeline and HMR, so caching there would go stale.
if (import.meta.env.PROD && 'serviceWorker' in navigator) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => {
      /* The service worker is a progressive enhancement; ignore failures. */
    });
  });
}
