/**
 * Authentication gate. Renders `<Login />` when no user is present,
 * otherwise renders `<AppShell />` (sidebar + routed content).
 *
 * Auth state lives in `context/UserProvider`; this component is purely UI.
 */
import { useUser } from '../../context/UserContext';
import Login from './Login';
import AppShell from '../AppShell';

export default function AuthGate() {
  const { user, login } = useUser();

  if (!user) {
    return <Login onLogin={login} />;
  }

  return <AppShell />;
}
