import { useState } from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
import Sidebar from './nav/Sidebar';
import BottomNav from './nav/BottomNav';
import RequireRole from './auth/RequireRole';
import styles from './AppShell.module.css';
import { useIsMobile } from '../hooks/core/useMediaQuery';
import ErrorBoundary from './ui/ErrorBoundary';
import { routes } from './routes';
import { SettingsProvider } from '../context/SettingsProvider';

/**
 * Renders the app's route table (`components/routes.tsx` — the single source of
 * truth, shared with `domain/navigation` and guarded by `routes.test.ts`).
 * Restricted routes are wrapped in `RequireRole` per their `minRole`.
 */
function AppRoutes() {
  return (
    <Routes>
      {routes.map((route) => (
        <Route
          key={route.path}
          path={route.path}
          element={
            route.minRole ? (
              <RequireRole role={route.minRole}>{route.element}</RequireRole>
            ) : (
              route.element
            )
          }
        />
      ))}
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

/**
 * Authenticated shell: sidebar + routed content. Rendered only when a user is
 * present (see `AuthGate`), so `useUser()` is always safe here.
 *
 * Mobile (<= 768px) swaps the fixed desktop sidebar for a top app bar + bottom
 * tab bar; desktop keeps the collapsible sidebar.
 *
 * Wrapped in `SettingsProvider`: the personal settings (default subject
 * filter, posts-page layout) are shared state that both the Settings page and
 * the posts page consume.
 */
function AppShellContent() {
  const [sidebarNarrow, setSidebarNarrow] = useState(true);
  const isMobile = useIsMobile();

  if (isMobile) {
    return (
      <>
        <div className={`${styles.main} ${styles.mainMobile}`}>
          <ErrorBoundary>
            <AppRoutes />
          </ErrorBoundary>
        </div>
        <BottomNav />
      </>
    );
  }

  return (
    <div className={`${styles.shell} ${sidebarNarrow ? styles.narrow : ''}`}>
      <Sidebar narrow={sidebarNarrow} onToggle={() => setSidebarNarrow((prev) => !prev)} />
      <div className={styles.main}>
        <ErrorBoundary>
          <AppRoutes />
        </ErrorBoundary>
      </div>
    </div>
  );
}

export default function AppShell() {
  return (
    <SettingsProvider>
      <AppShellContent />
    </SettingsProvider>
  );
}
