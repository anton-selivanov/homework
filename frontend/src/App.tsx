/**
 * App entry point.
 *
 * Owns the two top-level concerns:
 *   - `UserProvider` — authentication state (user, role, login, logout)
 *   - `BrowserRouter` — routing (rendered above AuthGate so Login and
 *                        AppShell share the same router context)
 */
import { BrowserRouter, Routes, Route } from 'react-router-dom';
import { UserProvider } from './context/UserProvider';
import { ToastProvider } from './context/ToastProvider';
import AuthGate from './components/auth/AuthGate';

export default function App() {
  return (
    <ToastProvider>
      <UserProvider>
        <BrowserRouter>
          <Routes>
            <Route path="*" element={<AuthGate />} />
          </Routes>
        </BrowserRouter>
      </UserProvider>
    </ToastProvider>
  );
}
